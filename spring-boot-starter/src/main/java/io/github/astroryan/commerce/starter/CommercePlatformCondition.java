package io.github.astroryan.commerce.starter;

import io.github.astroryan.commerce.Platform;
import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.ClassUtils;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Decides whether a platform is active in this application. It is the one activation rule of the
 * starter, used with the four prefixes {@code commerce.shopify}, {@code commerce.shopline-global},
 * {@code commerce.shopline-asia} and {@code commerce.cafe24}:
 *
 * <ul>
 *   <li>The platform's module is not on the classpath: never.</li>
 *   <li>{@code commerce.<key>.enabled=false}: never.</li>
 *   <li>{@code commerce.<key>.enabled=true}: always; the configuration is then validated, and an
 *       incomplete one stops the application ({@link #requireConfigured}).</li>
 *   <li>Not set: when one of the platform's credential keys has a value.</li>
 * </ul>
 * An application that has a platform module on its classpath only for its types sets none of these
 * and starts without the SDK's beans.
 */
public class CommercePlatformCondition extends SpringBootCondition {

    /**
     * @param name            how messages call the platform
     * @param entryClass      a class of the platform's module
     * @param required        the keys an active platform cannot work without
     * @param alsoActivatedBy further keys whose presence shows that the platform is meant to be used
     */
    private record Settings(String name, String entryClass, List<String> required, List<String> alsoActivatedBy) {
    }

    private static final Map<Platform, Settings> SETTINGS = new EnumMap<>(Map.of(
        Platform.SHOPIFY, new Settings("Shopify", "io.github.astroryan.commerce.shopify.Shopify",
            List.of("client-id", "client-secret"), List.of()),
        Platform.SHOPLINE_GLOBAL, new Settings("SHOPLINE global", "io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal",
            List.of("app-key", "app-secret"), List.of()),
        // Only the User-Agent is always needed; an app's credentials without it are a partial configuration
        Platform.SHOPLINE_ASIA, new Settings("SHOPLINE Asia", "io.github.astroryan.commerce.shoplineasia.ShoplineAsia",
            List.of("user-agent"), List.of("client-id", "client-secret")),
        Platform.CAFE24, new Settings("Cafe24", "io.github.astroryan.commerce.cafe24.Cafe24",
            List.of("client-id", "client-secret"), List.of())));

    @Override
    public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Platform[] named = metadata.getAnnotations().get(ConditionalOnCommercePlatform.class).getEnumArray("value", Platform.class);
        Platform[] platforms = named.length > 0 ? named : Platform.values();

        List<String> reasons = new ArrayList<>();
        for (Platform platform : platforms) {
            ConditionOutcome outcome = outcome(context.getEnvironment(), context.getClassLoader(), platform);
            if (outcome.isMatch()) {
                return outcome;
            }
            reasons.add(outcome.getMessage());
        }
        return ConditionOutcome.noMatch(String.join("; ", reasons));
    }

    private static ConditionOutcome outcome(Environment environment, ClassLoader classLoader, Platform platform) {
        Settings settings = SETTINGS.get(platform);
        ConditionMessage.Builder message = ConditionMessage.forCondition("Commerce SDK " + settings.name());
        if (!ClassUtils.isPresent(settings.entryClass(), classLoader)) {
            return ConditionOutcome.noMatch(message.didNotFind("class").items(settings.entryClass()));
        }

        String enabledKey = key(platform, "enabled");
        String enabled = value(environment, enabledKey);
        if (StringUtils.hasText(enabled)) {
            return Boolean.parseBoolean(enabled.trim())
                ? ConditionOutcome.match(message.because(enabledKey + " is true"))
                : ConditionOutcome.noMatch(message.because(enabledKey + " is " + enabled));
        }
        List<String> activating = new ArrayList<>(settings.required());
        activating.addAll(settings.alsoActivatedBy());
        for (String name : activating) {
            if (StringUtils.hasText(value(environment, key(platform, name)))) {
                return ConditionOutcome.match(message.foundExactly(key(platform, name)));
            }
        }
        return ConditionOutcome.noMatch(message.didNotFind("property", "properties")
            .items(activating.stream().map(name -> key(platform, name)).toList()));
    }

    /**
     * Stops the application when an active platform lacks a key it cannot work without.
     *
     * @throws IllegalStateException naming every missing key
     */
    public static void requireConfigured(Environment environment, Platform platform) {
        Settings settings = SETTINGS.get(platform);
        List<String> missing = settings.required().stream()
            .map(name -> key(platform, name))
            .filter(key -> !StringUtils.hasText(value(environment, key)))
            .toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException(settings.name() + " is switched on but not configured: set "
                + String.join(" and ", missing) + ", or set " + key(platform, "enabled") + "=false");
        }
    }

    private static String key(Platform platform, String name) {
        return "commerce." + platform.key() + "." + name;
    }

    // Through the binder, so that client-id, clientId and CLIENT_ID are the same key here as in the properties classes
    private static String value(Environment environment, String key) {
        return Binder.get(environment).bind(key, String.class).orElse(null);
    }
}
