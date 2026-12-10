package io.github.astroryan.commerce.starter.shoplineasia;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.starter.CommercePlatformCondition;
import io.github.astroryan.commerce.starter.ConditionalOnCommercePlatform;
import io.github.astroryan.commerce.starter.webhook.PlatformWebhookVerifier;
import io.github.astroryan.commerce.starter.webhook.WebhookHandler;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;

import java.time.Duration;

/**
 * Auto-configuration for SHOPLINE Asia. It is considered only when the module
 * {@code commerce-sdk-shopline-asia} is on the classpath, and registers its beans only when SHOPLINE
 * Asia is configured or switched on ({@link CommercePlatformCondition}), so an application that does
 * not use the platform starts without it.
 *
 * <p>The beans: the entry class {@link ShoplineAsia} (the native clients, the OAuth flow, the
 * webhook verifier) on the application's one {@link CommerceRuntime}, and its adapter for
 * {@code Commerce.of(..)}. The runtime is not defined here: the platforms of an application share
 * one, with its token store and its listeners.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.shoplineasia.ShoplineAsia")
@ConditionalOnCommercePlatform(Platform.SHOPLINE_ASIA)
@EnableConfigurationProperties(ShoplineAsiaProperties.class)
public class ShoplineAsiaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ShoplineAsia shoplineAsia(ShoplineAsiaProperties properties, CommerceRuntime runtime, Environment environment) {
        CommercePlatformCondition.requireConfigured(environment, Platform.SHOPLINE_ASIA);
        return ShoplineAsia.create(ShoplineAsiaApp.builder(properties.getUserAgent())
            .clientId(properties.getClientId())
            .clientSecret(properties.getClientSecret())
            .scopes(properties.getScopes().toArray(String[]::new))
            .redirectUri(properties.getRedirectUri())
            .applicationId(properties.getApplicationId())
            .unsignedWebhookMerchantId(properties.getUnsignedWebhookMerchantId())
            .timeZone(properties.getTimeZone())
            .build(), runtime);
    }

    /** One of the adapters the application's {@code Commerce} is made of. */
    @Bean
    @ConditionalOnMissingBean(name = "shoplineAsiaCommerceAdapter")
    public CommerceAdapter shoplineAsiaCommerceAdapter(ShoplineAsia shoplineAsia) {
        return shoplineAsia.adapter();
    }

    /**
     * What the webhook endpoint verifies the deliveries of {@code /webhooks/shopline-asia} with. The
     * verifier also answers the subscription handshake.
     */
    @Bean
    public PlatformWebhookVerifier shoplineAsiaPlatformWebhookVerifier(ShoplineAsia shoplineAsia) {
        return new PlatformWebhookVerifier(Platform.SHOPLINE_ASIA, shoplineAsia.webhookVerifier());
    }

    /**
     * Saves the app installation token that SHOPLINE Asia sends by webhook, and deletes it on
     * revocation, before the application's handlers see the delivery. When the token store fails,
     * the endpoint answers 500 and the platform delivers again.
     *
     * <p>It acts on signed deliveries only. An unsigned delivery, which the endpoint accepts for
     * {@code commerce.shopline-asia.unsigned-webhook-merchant-id}, never reaches it (it does not
     * declare {@code acceptsUnsigned}), and {@code acceptInstallationToken} ignores one anyway: a
     * request anyone can send must not replace or delete a merchant's token.
     */
    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE)
    @ConditionalOnProperty(prefix = "commerce.webhook", name = "enabled", havingValue = "true")
    public WebhookHandler shoplineAsiaInstallationTokenHandler(ShoplineAsia shoplineAsia) {
        return webhook -> {
            if (webhook.platform() == Platform.SHOPLINE_ASIA) {
                shoplineAsia.auth().acceptInstallationToken(webhook).block(Duration.ofSeconds(10));
            }
        };
    }
}
