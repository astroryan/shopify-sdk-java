package io.github.astroryan.commerce.starter.shopify;

import org.springframework.boot.autoconfigure.condition.ConditionMessage;
import org.springframework.boot.autoconfigure.condition.ConditionOutcome;
import org.springframework.boot.autoconfigure.condition.SpringBootCondition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;
import org.springframework.util.StringUtils;

/**
 * Decides whether the auto-configuration registers the Shopify beans.
 *
 * <ul>
 *   <li>{@code commerce.shopify.enabled=false}: never.</li>
 *   <li>{@code commerce.shopify.enabled=true}: always; the configuration is then validated and an
 *       incomplete one stops the application.</li>
 *   <li>Not set: when Shopify configuration is present, that is {@code commerce.shopify.client-id} or
 *       {@code commerce.shopify.client-secret} has a value.</li>
 * </ul>
 * An application that has the Shopify module on its classpath only for its types sets none of
 * these and starts without the SDK's beans.
 */
class ShopifyConfiguredCondition extends SpringBootCondition {

    static final String ENABLED = "commerce.shopify.enabled";
    static final String CLIENT_ID = "commerce.shopify.client-id";
    static final String CLIENT_SECRET = "commerce.shopify.client-secret";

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
        if (StringUtils.hasText(environment.getProperty(CLIENT_ID))) {
            return ConditionOutcome.match(message.foundExactly(CLIENT_ID));
        }
        if (StringUtils.hasText(environment.getProperty(CLIENT_SECRET))) {
            return ConditionOutcome.match(message.foundExactly(CLIENT_SECRET));
        }
        return ConditionOutcome.noMatch(message.didNotFind("property", "properties")
            .items(CLIENT_ID, CLIENT_SECRET));
    }
}
