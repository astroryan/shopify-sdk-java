package io.github.astroryan.commerce.starter.shoplineglobal;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobalApp;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.starter.CommerceAutoConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class ShoplineGlobalAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(CommerceAutoConfiguration.class, ShoplineGlobalAutoConfiguration.class));

    @Configuration(proxyBeanMethods = false)
    static class SharedRuntime {

        // Closed with the context: CommerceRuntime is AutoCloseable
        @Bean
        CommerceRuntime commerceRuntime() {
            return CommerceRuntime.builder().build();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class OwnApp {

        @Bean
        ShoplineGlobalApp ownApp() {
            return ShoplineGlobalApp.builder().appKey("own-key").appSecret("own-secret").build();
        }
    }

    @Test
    void withoutAnAppKeyThereIsNoShoplineGlobalBean() {
        contextRunner.withUserConfiguration(SharedRuntime.class).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(ShoplineGlobal.class);
            assertThat(context).doesNotHaveBean(CommerceAdapter.class);
            assertThat(context).doesNotHaveBean(ShoplineGlobalProperties.class);
        });
    }

    @Test
    void theAppIsBoundFromThePropertiesAndTheEntryAndItsAdapterAreBeans() {
        contextRunner.withUserConfiguration(SharedRuntime.class)
            .withPropertyValues(
                "commerce.shopline-global.app-key=test-app-key",
                "commerce.shopline-global.app-secret=test-app-secret",
                "commerce.shopline-global.scopes=read_products,read_orders",
                "commerce.shopline-global.redirect-uri=https://app.example/shopline/callback")
            .run(context -> {
                assertThat(context).hasNotFailed();
                ShoplineGlobalApp app = context.getBean(ShoplineGlobalApp.class);
                assertThat(app.appKey()).isEqualTo("test-app-key");
                assertThat(app.appSecret()).isEqualTo("test-app-secret");
                assertThat(app.scopes()).containsExactly("read_products", "read_orders");
                assertThat(app.redirectUri()).isEqualTo("https://app.example/shopline/callback");

                ShoplineGlobal shoplineGlobal = context.getBean(ShoplineGlobal.class);
                CommerceAdapter adapter = context.getBean(CommerceAdapter.class);
                assertThat(adapter).isSameAs(shoplineGlobal.adapter());
                assertThat(adapter.platform()).isEqualTo(Platform.SHOPLINE_GLOBAL);
                assertThat(adapter.client(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme")).store().storeId()).isEqualTo("acme");
                assertThat(shoplineGlobal.webhookVerifier()).isNotNull();
            });
    }

    @Test
    void anAppBeanOfTheApplicationReplacesTheOneFromTheProperties() {
        contextRunner.withUserConfiguration(SharedRuntime.class, OwnApp.class)
            .withPropertyValues("commerce.shopline-global.app-key=test-app-key", "commerce.shopline-global.app-secret=test-app-secret")
            .run(context -> {
                assertThat(context).hasSingleBean(ShoplineGlobalApp.class);
                assertThat(context.getBean(ShoplineGlobalApp.class).appKey()).isEqualTo("own-key");
                assertThat(context).hasSingleBean(ShoplineGlobal.class);
            });
    }
}
