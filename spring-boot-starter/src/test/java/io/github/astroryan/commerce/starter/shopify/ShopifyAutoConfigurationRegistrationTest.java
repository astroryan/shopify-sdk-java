package io.github.astroryan.commerce.starter.shopify;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.ShopifyApi;
import io.github.astroryan.commerce.shopify.config.JacksonConfiguration;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLClient;
import io.github.astroryan.commerce.shopify.model.product.Product;
import io.github.astroryan.commerce.shopify.client.rest.RestClient;
import io.github.astroryan.commerce.shopify.client.rest.RestClientImpl;
import io.github.astroryan.commerce.shopify.exception.ShopifyConfigException;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import io.github.astroryan.commerce.shopify.service.product.ProductService;
import io.github.astroryan.commerce.shopify.session.InMemorySessionStore;
import io.github.astroryan.commerce.shopify.session.SessionStore;
import io.github.astroryan.commerce.starter.webhook.WebhookController;
import io.github.astroryan.commerce.shopify.webhook.WebhookProcessor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.test.util.ReflectionTestUtils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Starts an application the way a consumer of the SDK does: with Spring Boot auto-configuration
 * and without component scanning of {@code io.github.astroryan.commerce.shopify}. The SDK must configure itself.
 */
class ShopifyAutoConfigurationRegistrationTest {

    private static final String[] REQUIRED_PROPERTIES = {
        "shopify.api-key=test-api-key",
        "shopify.api-secret-key=test-api-secret",
        "shopify.host-name=test-app.example.com"
    };

    // @EnableAutoConfiguration does not scan for components.
    // @TestConfiguration keeps these classes out of the component scan of TestApplication in other tests.
    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ConsumerApplication {
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ConsumerApplicationWithSessionStore {
        @Bean
        SessionStore consumerSessionStore() {
            return Mockito.mock(SessionStore.class);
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

            ShopifyApi shopifyApi = context.getBean(ShopifyApi.class);
            assertThat(shopifyApi.getConfig().getApiVersion()).isEqualTo(ApiVersion.LATEST);
            assertThat(shopifyApi.getProducts()).isSameAs(context.getBean(ProductService.class));
            assertThat(shopifyApi.getGraphQLClient()).isSameAs(context.getBean(ShopifyGraphQLClient.class));
            assertThat(shopifyApi.getStorefrontGraphQLClient()).isSameAs(context.getBean(StorefrontGraphQLClient.class));
            assertThat(shopifyApi.getWebhooks()).isSameAs(context.getBean(WebhookProcessor.class));
            assertThat(context.getBean(RestClient.class)).isExactlyInstanceOf(RestClientImpl.class);
            assertThat(context.getBean(SessionStore.class)).isExactlyInstanceOf(InMemorySessionStore.class);

            // The webhook endpoint is a component found by scanning only
            assertThat(context.getBeanNamesForType(WebhookController.class)).isEmpty();
        }
    }

    @Test
    @DisplayName("Should read Shopify responses with a mapper that tolerates unknown fields and enum values")
    void readsResponsesWithTolerantMapper() throws Exception {
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class, REQUIRED_PROPERTIES)) {
            // The mapper that the SDK's services are built with in this application. It is the SDK's own
            // bean, injected by the qualifier @ShopifyObjectMapper; the application's mapper is another bean
            // (ShopifyObjectMapperIsolationTest shows that, and that the services really read with this one).
            ObjectMapper objectMapper = context.getBean(ShopifyObjectMapper.BEAN_NAME, ObjectMapper.class);
            assertThat(ReflectionTestUtils.getField(context.getBean(ProductService.class), "objectMapper")).isSameAs(objectMapper);
            assertThat(ReflectionTestUtils.getField(context.getBean(GraphQLClient.class), "objectMapper")).isSameAs(objectMapper);
            assertThat(ReflectionTestUtils.getField(context.getBean(RestClient.class), "objectMapper")).isSameAs(objectMapper);

            assertThat(objectMapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isFalse();
            // Shopify adds enum values in new API versions; JacksonConfiguration enables this for that reason
            assertThat(objectMapper.isEnabled(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)).isTrue();

            Product product = objectMapper.readValue(
                "{\"id\":\"gid://shopify/Product/1\",\"status\":\"A_STATUS_ADDED_LATER\",\"fieldAddedLater\":true,"
                    + "\"createdAt\":\"2026-09-12T08:15:30Z\"}", Product.class);
            assertThat(product.getStatus()).isNull();
            assertThat(product.getId().getValue()).isEqualTo("gid://shopify/Product/1");
            assertThat(product.getCreatedAt()).isNotNull();
        }
    }

    @Test
    @DisplayName("Should verify webhooks with shopify.webhook-secret when it is set, and with the API secret key otherwise")
    void bindsWebhookSecret() {
        String payload = "{\"id\":1}";

        try (ConfigurableApplicationContext context = start(ConsumerApplication.class, REQUIRED_PROPERTIES)) {
            assertThat(context.getBean(ShopifyAuthContext.class).hasWebhookSecret()).isFalse();
            WebhookProcessor processor = context.getBean(WebhookProcessor.class);
            assertThat(processor.verifyWebhookSignature(payload, sign(payload, "test-api-secret"))).isTrue();
            assertThat(processor.verifyWebhookSignature(payload, sign(payload, "another-key"))).isFalse();
        }

        try (ConfigurableApplicationContext context = start(ConsumerApplication.class,
                "shopify.api-key=test-api-key",
                "shopify.api-secret-key=test-api-secret",
                "shopify.host-name=test-app.example.com",
                "shopify.webhook-secret=secret-of-an-admin-webhook")) {
            assertThat(context.getBean(ShopifyAuthContext.class).getWebhookSecret()).isEqualTo("secret-of-an-admin-webhook");
            WebhookProcessor processor = context.getBean(WebhookProcessor.class);
            assertThat(processor.verifyWebhookSignature(payload, sign(payload, "secret-of-an-admin-webhook"))).isTrue();
            assertThat(processor.verifyWebhookSignature(payload, sign(payload, "test-api-secret"))).isFalse();
        }
    }

    private static String sign(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("Should bind the API version and use a session store the application defines")
    void usesPropertiesAndBeansOfTheApplication() {
        try (ConfigurableApplicationContext context = start(ConsumerApplicationWithSessionStore.class,
                "shopify.api-key=test-api-key",
                "shopify.api-secret-key=test-api-secret",
                "shopify.host-name=test-app.example.com",
                "shopify.api-version=2026-07")) {
            assertThat(context.getBean(ShopifyApi.class).getConfig().getApiVersion()).isEqualTo(ApiVersion.JULY_26);
            assertThat(context.getBeansOfType(SessionStore.class)).containsOnlyKeys("consumerSessionStore");
        }
    }

    private static void assertNoSdkBeans(ConfigurableApplicationContext context) {
        assertThat(context.getBeanNamesForType(ShopifyAutoConfiguration.class)).isEmpty();
        assertThat(context.getBeanNamesForType(ShopifyApi.class)).isEmpty();
        assertThat(context.getBeanNamesForType(ShopifyAuthContext.class)).isEmpty();
        assertThat(context.getBeanNamesForType(GraphQLClient.class)).isEmpty();
        assertThat(context.getBeanNamesForType(ShopifyGraphQLClient.class)).isEmpty();
        assertThat(context.getBeanNamesForType(StorefrontGraphQLClient.class)).isEmpty();
        assertThat(context.getBeanNamesForType(RestClient.class)).isEmpty();
        assertThat(context.getBeanNamesForType(ProductService.class)).isEmpty();
        assertThat(context.getBeanNamesForType(WebhookProcessor.class)).isEmpty();
        assertThat(context.getBeanNamesForType(SessionStore.class)).isEmpty();
        assertThat(context.containsBean(ShopifyObjectMapper.BEAN_NAME)).isFalse();
    }

    @Test
    @DisplayName("Should start without SDK client beans when no Shopify configuration is present")
    void staysInactiveWithoutShopifyProperties() throws Exception {
        // An application that has the SDK on the classpath for its model classes only
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class)) {
            assertNoSdkBeans(context);

            // The model classes work without the SDK's beans
            Product product = new JacksonConfiguration().objectMapper()
                .readValue("{\"id\":\"gid://shopify/Product/1\"}", Product.class);
            assertThat(product.getId().getValue()).isEqualTo("gid://shopify/Product/1");
        }
    }

    @Test
    @DisplayName("Should stay inactive when only properties that are no credentials are set")
    void staysInactiveWithoutCredentialProperties() {
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class,
                "shopify.api-version=2026-07", "shopify.api-key=")) {
            assertNoSdkBeans(context);
        }
    }

    @Test
    @DisplayName("Should fail to start with a message that names the missing properties when the configuration is partial")
    void failsWithPartialProperties() {
        assertThatThrownBy(() -> start(ConsumerApplication.class, "shopify.api-key=test-api-key").close())
            .hasRootCauseInstanceOf(ShopifyConfigException.class)
            .rootCause()
            .hasMessageContaining("apiSecretKey")
            .hasMessageContaining("hostName");

        assertThatThrownBy(() -> start(ConsumerApplication.class, "shopify.admin-api-access-token=test-admin-token").close())
            .hasRootCauseInstanceOf(ShopifyConfigException.class);
    }

    @Test
    @DisplayName("Should validate the configuration when the SDK is switched on with shopify.enabled=true")
    void failsWhenEnabledWithoutProperties() {
        assertThatThrownBy(() -> start(ConsumerApplication.class, "shopify.enabled=true").close())
            .hasRootCauseInstanceOf(ShopifyConfigException.class)
            .rootCause()
            .hasMessageContaining("apiSecretKey")
            .hasMessageContaining("hostName")
            .hasMessageContaining("apiKey");
    }

    @Test
    @DisplayName("Should register no SDK beans when shopify.enabled=false, also with complete properties")
    void staysInactiveWhenSwitchedOff() {
        try (ConfigurableApplicationContext context = start(ConsumerApplication.class,
                "shopify.api-key=test-api-key",
                "shopify.api-secret-key=test-api-secret",
                "shopify.host-name=test-app.example.com",
                "shopify.enabled=false")) {
            assertNoSdkBeans(context);
        }
    }
}
