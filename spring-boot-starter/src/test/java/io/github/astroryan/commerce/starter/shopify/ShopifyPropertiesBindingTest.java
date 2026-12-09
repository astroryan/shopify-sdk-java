package io.github.astroryan.commerce.starter.shopify;

import io.github.astroryan.commerce.shopify.ShopifyApp;
import io.github.astroryan.commerce.starter.CommerceAutoConfiguration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The properties of {@code commerce.shopify.*} as an application writes them. The API version is no
 * property any more: a release of the SDK speaks one version.
 */
class ShopifyPropertiesBindingTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(CommerceAutoConfiguration.class, ShopifyAutoConfiguration.class))
        .withPropertyValues(
            "commerce.shopify.client-id=test-client-id",
            "commerce.shopify.client-secret=test-client-secret");

    @Test
    @DisplayName("Should bind scopes written as a list, the redirect URI and the grant")
    void testBindsScopesRedirectUriAndGrant() {
        contextRunner.withPropertyValues(
                "commerce.shopify.scopes=read_products, write_products,read_orders",
                "commerce.shopify.redirect-uri=https://app.example.com/auth/callback",
                "commerce.shopify.client-credentials=true").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context.getBean(ShopifyProperties.class).getScopes()).containsExactly("read_products", "write_products", "read_orders");
            ShopifyApp app = context.getBean(ShopifyApp.class);
            assertThat(app.scopes()).containsExactly("read_products", "write_products", "read_orders");
            assertThat(app.redirectUri()).isEqualTo(URI.create("https://app.example.com/auth/callback"));
            assertThat(app.clientCredentials()).isTrue();
        });
    }

    @Test
    @DisplayName("Should bind the credentials in the other spellings Spring Boot accepts, when the SDK is switched on")
    void testBindsRelaxedNames() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(CommerceAutoConfiguration.class, ShopifyAutoConfiguration.class))
            .withPropertyValues("commerce.shopify.clientId=id-in-camel-case", "commerce.shopify.client_secret=secret-with-underscore",
                "commerce.shopify.enabled=true")
            .run(context -> {
                assertThat(context).hasNotFailed();
                ShopifyApp app = context.getBean(ShopifyApp.class);
                assertThat(app.clientId()).isEqualTo("id-in-camel-case");
                assertThat(app.clientSecret()).isEqualTo("secret-with-underscore");
            });
    }

    @Test
    @DisplayName("Should use no scopes, no redirect URI and the authorization code grant by default")
    void testDefaults() {
        contextRunner.run(context -> {
            assertThat(context).hasNotFailed();
            ShopifyApp app = context.getBean(ShopifyApp.class);
            assertThat(app.scopes()).isEmpty();
            assertThat(app.redirectUri()).isNull();
            assertThat(app.clientCredentials()).isFalse();
            assertThat(context.getBean(ShopifyProperties.class).getWebhookSecret()).isNull();
        });
    }
}
