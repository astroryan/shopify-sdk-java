package io.github.astroryan.commerce.starter;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationStartedEvent;
import org.springframework.context.ApplicationListener;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.EnumerablePropertySource;
import org.springframework.core.env.PropertySource;

import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;

/**
 * Says once at start-up that the application still has properties of the 1.x starter. Version 2.0
 * renamed {@code shopify.*} to {@code commerce.shopify.*} and reads none of the old keys, so an
 * application that was upgraded without renaming them starts without any bean of the SDK and without
 * an error. The hint names the keys, never their values.
 *
 * <p>It is an application listener of {@code META-INF/spring.factories}, not a bean: an application
 * without a {@code commerce.*} property still gets no bean of the SDK.
 */
public class LegacyShopifyPropertiesHint implements ApplicationListener<ApplicationStartedEvent> {

    private static final Logger log = LoggerFactory.getLogger(LegacyShopifyPropertiesHint.class);

    private static final String LEGACY_PREFIX = "shopify.";

    @Override
    public void onApplicationEvent(ApplicationStartedEvent event) {
        // Once per application: a child context has the same environment
        if (event.getApplicationContext().getParent() != null) {
            return;
        }
        Set<String> legacy = legacyKeys(event.getApplicationContext().getEnvironment());
        if (!legacy.isEmpty()) {
            log.warn("The configuration has {} of the 1.x starter: {}. Version 2.0 does not read them. Its keys "
                    + "are under commerce.shopify (shopify.api-key is commerce.shopify.client-id, shopify.api-secret-key is "
                    + "commerce.shopify.client-secret); without them no bean of the Commerce SDK for Shopify is registered.",
                legacy.size() == 1 ? "a property" : legacy.size() + " properties", String.join(", ", legacy));
        }
    }

    /**
     * The names of the properties under {@code shopify.}, as they are written in the application's property
     * sources. Environment variables ({@code SHOPIFY_API_KEY}) are not looked at: Shopify's own tools set
     * variables of that form on a developer's machine, and the hint would be wrong more often than right.
     */
    static Set<String> legacyKeys(ConfigurableEnvironment environment) {
        Set<String> keys = new TreeSet<>();
        for (PropertySource<?> source : environment.getPropertySources()) {
            if (source instanceof EnumerablePropertySource<?> enumerable) {
                for (String name : enumerable.getPropertyNames()) {
                    if (name.toLowerCase(Locale.ROOT).startsWith(LEGACY_PREFIX)) {
                        keys.add(name);
                    }
                }
            }
        }
        return keys;
    }
}
