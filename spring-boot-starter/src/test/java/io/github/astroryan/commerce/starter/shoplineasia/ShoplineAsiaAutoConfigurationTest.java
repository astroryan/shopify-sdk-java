package io.github.astroryan.commerce.starter.shoplineasia;

import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.starter.CommerceAutoConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

@DisplayName("SHOPLINE Asia auto-configuration")
class ShoplineAsiaAutoConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(CommerceAutoConfiguration.class, ShoplineAsiaAutoConfiguration.class));

    @Test
    @DisplayName("Without commerce.shopline-asia.user-agent there is no SHOPLINE Asia bean, and no runtime is needed")
    void inactiveWithoutConfiguration() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(ShoplineAsia.class);
            assertThat(context).doesNotHaveBean(CommerceAdapter.class);
        });
    }

    @Test
    @DisplayName("With the user agent set, the entry class and its adapter are beans on the application's runtime")
    void registersTheEntryClassAndTheAdapter() {
        contextRunner
            .withBean(CommerceRuntime.class, () -> CommerceRuntime.builder().build())
            .withPropertyValues("commerce.shopline-asia.user-agent=my-handle",
                "commerce.shopline-asia.client-id=client", "commerce.shopline-asia.client-secret=secret",
                "commerce.shopline-asia.scopes=products,orders",
                "commerce.shopline-asia.redirect-uri=https://app.example/oauth/callback",
                "commerce.shopline-asia.application-id=5e840cae77cb07003243f7c7")
            .run(context -> {
                assertThat(context).hasSingleBean(ShoplineAsia.class);
                CommerceAdapter adapter = context.getBean(CommerceAdapter.class);
                assertThat(adapter.platform()).isEqualTo(Platform.SHOPLINE_ASIA);
                assertThat(adapter).isSameAs(context.getBean(ShoplineAsia.class).adapter());
                ShoplineAsiaProperties properties = context.getBean(ShoplineAsiaProperties.class);
                assertThat(properties.getScopes()).containsExactly("products", "orders");
                assertThat(context.getBean(ShoplineAsia.class).auth().authorizationUrl("state").toString())
                    .contains("client_id=client");
            });
    }

    @Test
    @DisplayName("With the user agent set and no runtime of the application, SHOPLINE Asia runs on the common runtime")
    void runsOnTheCommonRuntime() {
        contextRunner.withPropertyValues("commerce.shopline-asia.user-agent=my-handle").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).hasSingleBean(ShoplineAsia.class);
            assertThat(context).hasSingleBean(CommerceRuntime.class);
            assertThat(context.getBean(Commerce.class).platforms()).containsExactly(Platform.SHOPLINE_ASIA);
        });
    }
}
