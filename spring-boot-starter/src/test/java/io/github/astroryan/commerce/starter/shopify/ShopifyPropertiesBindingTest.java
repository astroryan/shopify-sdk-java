package io.github.astroryan.commerce.starter.shopify;

import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ShopifyPropertiesBindingTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withUserConfiguration(ShopifyAutoConfiguration.class)
        .withPropertyValues(
            "shopify.api-key=test-api-key",
            "shopify.api-secret-key=test-api-secret",
            "shopify.host-name=app.example.com",
            "shopify.scopes=read_products");

    @Test
    @DisplayName("Should bind the API version written as Shopify writes it")
    void testBindsVersionString() {
        contextRunner.withPropertyValues("shopify.api-version=2026-07").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ShopifyProperties.class).getApiVersion()).isEqualTo(ApiVersion.JULY_26);
            assertThat(context.getBean(ShopifyAuthContext.class).getApiVersion()).isEqualTo(ApiVersion.JULY_26);
        });
    }

    @Test
    @DisplayName("Should bind the API version written as the enum constant")
    void testBindsConstantName() {
        contextRunner.withPropertyValues("shopify.api-version=JANUARY_26").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ShopifyProperties.class).getApiVersion()).isEqualTo(ApiVersion.JANUARY_26);
        });
    }

    @Test
    @DisplayName("Should use the latest stable API version by default")
    void testDefaultsToLatest() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ShopifyAuthContext.class).getApiVersion()).isEqualTo(ApiVersion.LATEST);
            assertThat(ApiVersion.LATEST.getVersion()).isEqualTo("2026-10");
        });
    }
}
