package io.github.astroryan.commerce.starter.shoplineglobal;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobalApp;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Auto-configuration for SHOPLINE global. It is considered only when the module
 * {@code commerce-sdk-shopline-global} is on the classpath, and registers its beans only when
 * {@code commerce.shopline-global.app-key} is set:
 * <ul>
 *   <li>{@link ShoplineGlobalApp}, from {@code commerce.shopline-global.*};</li>
 *   <li>{@link ShoplineGlobal}, the entry to the native clients, the authorization flow and the webhook
 *       verifier, on the application's one {@link CommerceRuntime};</li>
 *   <li>its {@link CommerceAdapter}, which the unified {@code Commerce} is made of.</li>
 * </ul>
 * The {@code CommerceRuntime} bean is not defined here: it is shared by all platforms.
 */
@AutoConfiguration
@ConditionalOnClass(name = "io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal")
@ConditionalOnProperty(prefix = ShoplineGlobalProperties.PREFIX, name = "app-key")
@EnableConfigurationProperties(ShoplineGlobalProperties.class)
public class ShoplineGlobalAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public ShoplineGlobalApp shoplineGlobalApp(ShoplineGlobalProperties properties) {
        ShoplineGlobalApp.Builder app = ShoplineGlobalApp.builder()
            .appKey(properties.getAppKey())
            .appSecret(properties.getAppSecret())
            .scopes(properties.getScopes().toArray(String[]::new));
        if (properties.getRedirectUri() != null) {
            app.redirectUri(properties.getRedirectUri());
        }
        return app.build();
    }

    @Bean
    @ConditionalOnMissingBean
    public ShoplineGlobal shoplineGlobal(ShoplineGlobalApp app, CommerceRuntime runtime) {
        return ShoplineGlobal.create(app, runtime);
    }

    @Bean
    public CommerceAdapter shoplineGlobalCommerceAdapter(ShoplineGlobal shoplineGlobal) {
        return shoplineGlobal.adapter();
    }
}
