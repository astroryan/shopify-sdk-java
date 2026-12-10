package io.github.astroryan.commerce.starter.shopify;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.InMemoryTokenStore;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.shopify.Shopify;
import io.github.astroryan.commerce.shopify.ShopifyApp;
import io.github.astroryan.commerce.shopify.admin.ShopifyAdminClient;
import io.github.astroryan.commerce.shopify.auth.JwtTokenValidator;
import io.github.astroryan.commerce.shopify.session.InMemorySessionStore;
import io.github.astroryan.commerce.shopify.session.SessionManager;
import io.github.astroryan.commerce.shopify.session.SessionStore;
import io.github.astroryan.commerce.shopify.webhook.ShopifyWebhookVerifier;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.starter.webhook.WebhookController;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Starts an application the way a consumer of the SDK does: with Spring Boot auto-configuration
 * and without component scanning of the SDK's packages. The SDK must configure itself, and only
 * when Shopify is configured (review finding 7).
 */
class ShopifyAutoConfigurationRegistrationTest {

    private static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "snowdevil.myshopify.com");
    private static final String[] REQUIRED_PROPERTIES = {
        "commerce.shopify.client-id=test-client-id",
        "commerce.shopify.client-secret=test-client-secret"
    };

    // @EnableAutoConfiguration does not scan for components.
    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ConsumerApplication {
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ConsumerApplicationWithStores {
        @Bean
        SessionStore consumerSessionStore() {
            return Mockito.mock(SessionStore.class);
        }

        @Bean
        TokenStore consumerTokenStore() {
            return new InMemoryTokenStore();
        }
    }

    private ConfigurableApplicationContext start(Class<?> application, String... properties) {
        return new SpringApplicationBuilder(application)
            .web(WebApplicationType.NONE)
            .properties(properties)
            .run();
    }

    @Test
    @DisplayName("Should configure the SDK through auto-configuration, without component scanning")
    void configuresSdkWithoutComponentScanning() {
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class, REQUIRED_PROPERTIES)) {
            assertThat(context.getBeanNamesForType(ShopifyAutoConfiguration.class)).hasSize(1);

            Shopify shopify = context.getBean(Shopify.class);
            assertThat(context.getBean(ShopifyApp.class).clientId()).isEqualTo("test-client-id");
            assertThat(shopify.admin(STORE)).isNotNull();

            // The adapter is the entry class's, and the common configuration makes Commerce of it
            CommerceAdapter adapter = context.getBean(CommerceAdapter.class);
            assertThat(adapter.platform()).isEqualTo(Platform.SHOPIFY);
            Commerce commerce = context.getBean(Commerce.class);
            assertThat(commerce.platforms()).containsExactly(Platform.SHOPIFY);
            assertThat(commerce.client(STORE).unwrap(ShopifyAdminClient.class)).isNotNull();

            assertThat(context.getBean(SessionStore.class)).isExactlyInstanceOf(InMemorySessionStore.class);
            assertThat(context.getBean(SessionManager.class)).isNotNull();
            assertThat(context.getBean(JwtTokenValidator.class)).isNotNull();
            assertThat(context.getBean(CommerceRuntime.class).tokenStore()).isInstanceOf(InMemoryTokenStore.class);

            // The webhook endpoint exists only when commerce.webhook.enabled=true, in a servlet application
            assertThat(context.getBeanNamesForType(WebhookController.class)).isEmpty();
        }
    }

    @Test
    @DisplayName("Should leave the application's ObjectMapper alone and read Shopify with the mapper of the runtime")
    void keepsTheSdkMapperApartFromTheApplicationsMapper() throws Exception {
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class, REQUIRED_PROPERTIES)) {
            // The ObjectMapper an application gets by type is Spring Boot's, with Spring Boot's defaults. The SDK's
            // is a second bean that is no default candidate (review finding 8): it replaces nothing, and Spring
            // Boot still creates its own.
            Map<String, ObjectMapper> mappers = context.getBeansOfType(ObjectMapper.class);
            assertThat(mappers).containsOnlyKeys("jacksonObjectMapper", "commerceObjectMapper");
            assertThat(context.getBean(ObjectMapper.class)).isSameAs(mappers.get("jacksonObjectMapper"));

            ObjectMapper sdkMapper = context.getBean(CommerceRuntime.class).mapper();
            assertThat(mappers.get("commerceObjectMapper")).isSameAs(sdkMapper);
            assertThat(sdkMapper).isNotSameAs(mappers.get("jacksonObjectMapper"));
            assertThat(sdkMapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isFalse();

            // Shopify adds fields and enum values in new API versions: the SDK reads both
            var product = sdkMapper.readValue(
                "{\"id\":\"gid://shopify/Product/1\",\"status\":\"A_STATUS_ADDED_LATER\",\"fieldAddedLater\":true,"
                    + "\"createdAt\":\"2026-09-12T08:15:30Z\"}", io.github.astroryan.commerce.shopify.admin.v2026_10.Product.class);
            assertThat(product.status()).isEqualTo(io.github.astroryan.commerce.shopify.admin.v2026_10.ProductStatus.UNKNOWN_TO_SDK);
            assertThat(product.id()).isEqualTo("gid://shopify/Product/1");
            assertThat(product.createdAt()).isNotNull();
        }
    }

    @Test
    @DisplayName("Should verify webhooks with commerce.shopify.webhook-secret when it is set, and with the client secret otherwise")
    void bindsWebhookSecret() {
        byte[] payload = "{\"id\":1}".getBytes(StandardCharsets.UTF_8);

        try (ConfigurableApplicationContext context = start(ConsumerApplication.class, REQUIRED_PROPERTIES)) {
            ShopifyWebhookVerifier verifier = context.getBean(ShopifyWebhookVerifier.class);
            assertThat(verifier.verify(delivery(payload, "test-client-secret")).store()).isEqualTo(STORE);
            assertThatThrownBy(() -> verifier.verify(delivery(payload, "another-key")))
                .isInstanceOf(WebhookVerificationException.class);
        }

        try (ConfigurableApplicationContext context = start(ConsumerApplication.class,
                "commerce.shopify.client-id=test-client-id",
                "commerce.shopify.client-secret=test-client-secret",
                "commerce.shopify.webhook-secret=secret-of-an-admin-webhook")) {
            ShopifyWebhookVerifier verifier = context.getBean(ShopifyWebhookVerifier.class);
            assertThat(verifier.verify(delivery(payload, "secret-of-an-admin-webhook")).topic()).isEqualTo("orders/create");
            assertThatThrownBy(() -> verifier.verify(delivery(payload, "test-client-secret")))
                .isInstanceOf(WebhookVerificationException.class);
        }
    }

    private static WebhookRequest delivery(byte[] payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return new WebhookRequest(payload, Map.of(
                "X-Shopify-Hmac-SHA256", List.of(Base64.getEncoder().encodeToString(mac.doFinal(payload))),
                "X-Shopify-Topic", List.of("orders/create"),
                "X-Shopify-Shop-Domain", List.of("snowdevil.myshopify.com"),
                "X-Shopify-Webhook-Id", List.of("b54557e4-bdd9-4b37-8a5f-bf7d70bcd043")), Map.of());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("Should bind the app's properties and use the session store and the token store the application defines")
    void usesPropertiesAndBeansOfTheApplication() {
        try (ConfigurableApplicationContext context = start(ConsumerApplicationWithStores.class,
                "commerce.shopify.client-id=test-client-id",
                "commerce.shopify.client-secret=test-client-secret",
                "commerce.shopify.scopes=read_products,write_orders",
                "commerce.shopify.redirect-uri=https://app.example/callback")) {
            ShopifyApp app = context.getBean(ShopifyApp.class);
            assertThat(app.scopes()).containsExactly("read_products", "write_orders");
            assertThat(app.redirectUri()).isEqualTo(URI.create("https://app.example/callback"));
            assertThat(context.getBeansOfType(SessionStore.class)).containsOnlyKeys("consumerSessionStore");
            assertThat(context.getBean(CommerceRuntime.class).tokenStore()).isSameAs(context.getBean("consumerTokenStore"));
        }
    }

    private static void assertNoSdkBeans(ConfigurableApplicationContext context) {
        assertThat(context.getBeanNamesForType(ShopifyAutoConfiguration.class)).isEmpty();
        assertThat(context.getBeanNamesForType(ShopifyProperties.class)).isEmpty();
        assertThat(context.getBeanNamesForType(Shopify.class)).isEmpty();
        assertThat(context.getBeanNamesForType(ShopifyApp.class)).isEmpty();
        assertThat(context.getBeanNamesForType(CommerceAdapter.class)).isEmpty();
        assertThat(context.getBeanNamesForType(CommerceRuntime.class)).isEmpty();
        assertThat(context.getBeanNamesForType(Commerce.class)).isEmpty();
        assertThat(context.getBeanNamesForType(TokenStore.class)).isEmpty();
        assertThat(context.containsBean("commerceObjectMapper")).isFalse();
        assertThat(context.getBeanNamesForType(ShopifyWebhookVerifier.class)).isEmpty();
        assertThat(context.getBeanNamesForType(JwtTokenValidator.class)).isEmpty();
        assertThat(context.getBeanNamesForType(SessionManager.class)).isEmpty();
        assertThat(context.getBeanNamesForType(SessionStore.class)).isEmpty();
    }

    @Test
    @DisplayName("Should start without SDK beans when no Shopify configuration is present")
    void staysInactiveWithoutShopifyProperties() throws Exception {
        // An application that has the SDK on the classpath for its types only
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class)) {
            assertNoSdkBeans(context);

            // The generated types work without the SDK's beans
            var product = io.github.astroryan.commerce.json.CommerceJson.mapper()
                .readValue("{\"id\":\"gid://shopify/Product/1\"}", io.github.astroryan.commerce.shopify.admin.v2026_10.Product.class);
            assertThat(product.id()).isEqualTo("gid://shopify/Product/1");
        }
    }

    @Test
    @DisplayName("Should stay inactive when only properties that are no credentials are set")
    void staysInactiveWithoutCredentialProperties() {
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class,
                "commerce.shopify.scopes=read_products", "commerce.shopify.client-id=", "shopify.api-key=legacy-key")) {
            assertNoSdkBeans(context);
        }
    }

    @Test
    @DisplayName("Should fail to start with a message that names the missing properties when the configuration is partial")
    void failsWithPartialProperties() {
        assertThatThrownBy(() -> start(ConsumerApplication.class, "commerce.shopify.client-id=test-client-id").close())
            .hasRootCauseInstanceOf(IllegalStateException.class)
            .rootCause()
            .hasMessageContaining("commerce.shopify.client-secret")
            .hasMessageNotContaining("commerce.shopify.client-id");

        assertThatThrownBy(() -> start(ConsumerApplication.class, "commerce.shopify.client-secret=test-client-secret").close())
            .hasRootCauseInstanceOf(IllegalStateException.class)
            .rootCause()
            .hasMessageContaining("commerce.shopify.client-id");
    }

    @Test
    @DisplayName("Should validate the configuration when the SDK is switched on with commerce.shopify.enabled=true")
    void failsWhenEnabledWithoutProperties() {
        assertThatThrownBy(() -> start(ConsumerApplication.class, "commerce.shopify.enabled=true").close())
            .hasRootCauseInstanceOf(IllegalStateException.class)
            .rootCause()
            .hasMessageContaining("commerce.shopify.client-id")
            .hasMessageContaining("commerce.shopify.client-secret");
    }

    @Test
    @DisplayName("Should register no SDK beans when commerce.shopify.enabled=false, also with complete properties")
    void staysInactiveWhenSwitchedOff() {
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class,
                "commerce.shopify.client-id=test-client-id",
                "commerce.shopify.client-secret=test-client-secret",
                "commerce.shopify.enabled=false")) {
            assertNoSdkBeans(context);
        }
    }
}
