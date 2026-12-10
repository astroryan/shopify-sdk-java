package io.github.astroryan.commerce.starter.cafe24;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.cafe24.webhook.Cafe24WebhookVerifier;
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

/**
 * Auto-configuration for Cafe24. It is considered only when the module {@code commerce-sdk-cafe24}
 * is on the classpath, and registers its beans when Cafe24 is configured or switched on
 * ({@link CommercePlatformCondition}): the entry class {@link Cafe24} on the application's one
 * {@link CommerceRuntime}, its adapter for {@code Commerce.of(..)}, and its webhook verifier.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.cafe24.Cafe24")
@ConditionalOnCommercePlatform(Platform.CAFE24)
@EnableConfigurationProperties(Cafe24Properties.class)
public class Cafe24AutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public Cafe24App cafe24App(Cafe24Properties properties, Environment environment) {
        CommercePlatformCondition.requireConfigured(environment, Platform.CAFE24);
        return Cafe24App.builder().clientId(properties.clientId()).clientSecret(properties.clientSecret())
            .scopes(properties.scopes() == null ? new String[0] : properties.scopes().toArray(String[]::new)).redirectUri(properties.redirectUri()).webhookKey(properties.webhookKey())
            .frontApiKey(properties.frontApiKey()).ordersSince(properties.ordersSince()).build();
    }

    @Bean
    @ConditionalOnMissingBean
    public Cafe24 cafe24(Cafe24App cafe24App, CommerceRuntime runtime) {
        return Cafe24.create(cafe24App, runtime);
    }

    /** One of the adapters the common configuration collects for {@code Commerce.of(..)}. */
    @Bean
    @ConditionalOnMissingBean(name = "cafe24CommerceAdapter")
    public CommerceAdapter cafe24CommerceAdapter(Cafe24 cafe24) {
        return cafe24.adapter();
    }

    @Bean
    @ConditionalOnMissingBean
    public Cafe24WebhookVerifier cafe24WebhookVerifier(Cafe24 cafe24) {
        return cafe24.webhookVerifier();
    }

    /** What the webhook endpoint verifies the deliveries of {@code /webhooks/cafe24} with. */
    @Bean
    public PlatformWebhookVerifier cafe24PlatformWebhookVerifier(Cafe24WebhookVerifier cafe24WebhookVerifier) {
        return new PlatformWebhookVerifier(Platform.CAFE24, cafe24WebhookVerifier);
    }
}
