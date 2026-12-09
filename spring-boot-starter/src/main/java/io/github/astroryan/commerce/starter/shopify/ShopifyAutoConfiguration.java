package io.github.astroryan.commerce.starter.shopify;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shopify.Shopify;
import io.github.astroryan.commerce.shopify.ShopifyApp;
import io.github.astroryan.commerce.shopify.auth.JwtTokenValidator;
import io.github.astroryan.commerce.shopify.session.InMemorySessionStore;
import io.github.astroryan.commerce.shopify.session.SessionManager;
import io.github.astroryan.commerce.shopify.session.SessionStore;
import io.github.astroryan.commerce.shopify.webhook.ShopifyWebhookVerifier;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Conditional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * Auto-configuration for Shopify: the entry class {@link Shopify} for the app of
 * {@code commerce.shopify.*}, its adapter for {@code Commerce.of(..)}, the webhook verifier and the
 * beans for online sessions. It is considered only when the module {@code commerce-sdk-shopify} is on
 * the classpath, and it registers its beans only when Shopify is configured or switched on
 * ({@link ShopifyConfiguredCondition}).
 *
 * <p>Nothing here turns on a feature of the application: no scheduling, no component scan, and no
 * {@code ObjectMapper} bean. The SDK reads and writes with the mapper of its {@link CommerceRuntime}.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.shopify.Shopify")
@Conditional(ShopifyConfiguredCondition.class)
@EnableConfigurationProperties(ShopifyProperties.class)
public class ShopifyAutoConfiguration {

    /**
     * The runtime that the platforms of one application share. It keeps tokens in the application's
     * {@link TokenStore} when there is one, otherwise in memory, and reports to every
     * {@link CommerceListener} bean.
     */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public CommerceRuntime commerceRuntime(ObjectProvider<TokenStore> tokenStore, ObjectProvider<CommerceListener> listeners) {
        CommerceRuntime.Builder runtime = CommerceRuntime.builder();
        tokenStore.ifAvailable(runtime::tokenStore);
        listeners.orderedStream().forEach(runtime::listener);
        return runtime.build();
    }

    @Bean
    @ConditionalOnMissingBean
    public ShopifyApp shopifyApp(ShopifyProperties properties) {
        List<String> missing = new ArrayList<>();
        if (!StringUtils.hasText(properties.getClientId())) {
            missing.add(ShopifyConfiguredCondition.CLIENT_ID);
        }
        if (!StringUtils.hasText(properties.getClientSecret())) {
            missing.add(ShopifyConfiguredCondition.CLIENT_SECRET);
        }
        if (!missing.isEmpty()) {
            throw new IllegalStateException("Shopify is switched on but not configured: set " + String.join(" and ", missing)
                + ", or set " + ShopifyConfiguredCondition.ENABLED + "=false");
        }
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
