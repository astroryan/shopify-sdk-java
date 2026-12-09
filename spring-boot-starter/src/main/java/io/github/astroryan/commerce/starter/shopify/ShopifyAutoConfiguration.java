package io.github.astroryan.commerce.starter.shopify;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.shopify.Shopify;
import io.github.astroryan.commerce.shopify.ShopifyApp;
import io.github.astroryan.commerce.shopify.auth.JwtTokenValidator;
import io.github.astroryan.commerce.shopify.session.InMemorySessionStore;
import io.github.astroryan.commerce.shopify.session.SessionManager;
import io.github.astroryan.commerce.shopify.session.SessionStore;
import io.github.astroryan.commerce.shopify.webhook.ShopifyWebhookVerifier;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.starter.CommercePlatformCondition;
import io.github.astroryan.commerce.starter.ConditionalOnCommercePlatform;
import io.github.astroryan.commerce.starter.webhook.PlatformWebhookVerifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.util.StringUtils;

/**
 * Auto-configuration for Shopify: the entry class {@link Shopify} for the app of
 * {@code commerce.shopify.*}, its adapter for {@code Commerce.of(..)}, the webhook verifier and the
 * beans for online sessions. It is considered only when the module {@code commerce-sdk-shopify} is on
 * the classpath, and it registers its beans only when Shopify is configured or switched on
 * ({@link CommercePlatformCondition}). The {@link CommerceRuntime} is the application's one, from the
 * common configuration.
 *
 * <p>Nothing here turns on a feature of the application: no scheduling and no component scan.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.shopify.Shopify")
@ConditionalOnCommercePlatform(Platform.SHOPIFY)
@EnableConfigurationProperties(ShopifyProperties.class)
public class ShopifyAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ShopifyApp shopifyApp(ShopifyProperties properties, Environment environment) {
        CommercePlatformCondition.requireConfigured(environment, Platform.SHOPIFY);
        return ShopifyApp.builder()
            .clientId(properties.getClientId().trim())
            .clientSecret(properties.getClientSecret().trim())
            .scopes(properties.getScopes().toArray(String[]::new))
            .redirectUri(properties.getRedirectUri())
            .clientCredentials(properties.isClientCredentials())
            .build();
    }

    @Bean
    @ConditionalOnMissingBean
    public Shopify shopify(ShopifyApp shopifyApp, CommerceRuntime commerceRuntime) {
        return Shopify.create(shopifyApp, commerceRuntime);
    }

    @Bean
    public CommerceAdapter shopifyCommerceAdapter(Shopify shopify) {
        return shopify.adapter();
    }

    /** Verifies with {@code commerce.shopify.webhook-secret} when it is set, otherwise with the client secret. */
    @Bean
    @ConditionalOnMissingBean
    public ShopifyWebhookVerifier shopifyWebhookVerifier(Shopify shopify, ShopifyProperties properties, CommerceRuntime commerceRuntime) {
        return StringUtils.hasText(properties.getWebhookSecret())
            ? new ShopifyWebhookVerifier(properties.getWebhookSecret().trim(), commerceRuntime.mapper())
            : shopify.webhookVerifier();
    }

    /** What the webhook endpoint verifies the deliveries of {@code /webhooks/shopify} with. */
    @Bean
    public PlatformWebhookVerifier shopifyPlatformWebhookVerifier(ShopifyWebhookVerifier shopifyWebhookVerifier) {
        return new PlatformWebhookVerifier(Platform.SHOPIFY, shopifyWebhookVerifier);
    }

    @Bean
    @ConditionalOnMissingBean
    public JwtTokenValidator shopifyJwtTokenValidator(ShopifyApp shopifyApp) {
        return new JwtTokenValidator(shopifyApp);
    }

    /** The store cleans up on a thread of its own, started and stopped with the application context. */
    @Bean(initMethod = "init", destroyMethod = "destroy")
    @ConditionalOnMissingBean(SessionStore.class)
    public InMemorySessionStore shopifySessionStore() {
        return new InMemorySessionStore();
    }

    @Bean
    @ConditionalOnMissingBean
    public SessionManager shopifySessionManager(SessionStore sessionStore, JwtTokenValidator jwtTokenValidator) {
        return new SessionManager(sessionStore, jwtTokenValidator);
    }
}
