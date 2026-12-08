package io.github.astroryan.commerce.starter.shopify;

import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Decides whether the auto-configuration registers the SDK's clients and services.
 *
 * <ul>
 *   <li>{@code shopify.enabled=false}: never.</li>
 *   <li>{@code shopify.enabled=true}: always; the configuration is then validated and an
 *       incomplete one stops the application.</li>
 *   <li>Not set: when Shopify configuration is present, that is {@code shopify.api-key} or
 *       {@code shopify.admin-api-access-token} has a value.</li>
 * </ul>
 * An application that has the SDK on its classpath only for the model classes sets none of
 * these and starts without the SDK's beans.
 */
class ShopifyConfiguredCondition extends SpringBootCondition {

    static final String ENABLED = "shopify.enabled";
    static final String API_KEY = "shopify.api-key";
    static final String ADMIN_API_ACCESS_TOKEN = "shopify.admin-api-access-token";

    @Override
    public ConditionOutcome getMatchOutcome(ConditionContext context, AnnotatedTypeMetadata metadata) {
        Environment environment = context.getEnvironment();
        ConditionMessage.Builder message = ConditionMessage.forCondition("Shopify SDK");

        String enabled = environment.getProperty(ENABLED);
        if (StringUtils.hasText(enabled)) {
            return Boolean.parseBoolean(enabled.trim())
                ? ConditionOutcome.match(message.because(ENABLED + " is true"))
                : ConditionOutcome.noMatch(message.because(ENABLED + " is " + enabled));
        }
        if (StringUtils.hasText(environment.getProperty(API_KEY))) {
            return ConditionOutcome.match(message.foundExactly(API_KEY));
        }
        if (StringUtils.hasText(environment.getProperty(ADMIN_API_ACCESS_TOKEN))) {
            return ConditionOutcome.match(message.foundExactly(ADMIN_API_ACCESS_TOKEN));
        }
        return ConditionOutcome.noMatch(message.didNotFind("property", "properties")
            .items(API_KEY, ADMIN_API_ACCESS_TOKEN));
    }
}
