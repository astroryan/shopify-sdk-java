package io.github.astroryan.commerce.starter.shoplineasia;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuration for SHOPLINE Asia. It is considered only when the module
 * {@code commerce-sdk-shopline-asia} is on the classpath, and registers its beans only when
 * {@code commerce.shopline-asia.user-agent} is set, so an application that does not use the
 * platform starts without it.
 *
 * <p>The beans: the entry class {@link ShoplineAsia} (the native clients, the OAuth flow, the
 * webhook verifier) on the application's one {@link CommerceRuntime}, and its adapter for
 * {@code Commerce.of(..)}. The runtime is not defined here: the platforms of an application share
 * one, with its token store and its listeners.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.shoplineasia.ShoplineAsia")
@ConditionalOnProperty(prefix = "commerce.shopline-asia", name = "user-agent")
@EnableConfigurationProperties(ShoplineAsiaProperties.class)
public class ShoplineAsiaAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ShoplineAsia shoplineAsia(ShoplineAsiaProperties properties, CommerceRuntime runtime) {
        return ShoplineAsia.create(ShoplineAsiaApp.builder(properties.getUserAgent())
            .clientId(properties.getClientId())
            .clientSecret(properties.getClientSecret())
            .scopes(properties.getScopes().toArray(String[]::new))
            .redirectUri(properties.getRedirectUri())
            .applicationId(properties.getApplicationId())
            .unsignedWebhookMerchantId(properties.getUnsignedWebhookMerchantId())
            .build(), runtime);
    }

    /** One of the adapters the application's {@code Commerce} is made of. */
    @Bean
    @ConditionalOnMissingBean(name = "shoplineAsiaCommerceAdapter")
    public CommerceAdapter shoplineAsiaCommerceAdapter(ShoplineAsia shoplineAsia) {
        return shoplineAsia.adapter();
    }
}
