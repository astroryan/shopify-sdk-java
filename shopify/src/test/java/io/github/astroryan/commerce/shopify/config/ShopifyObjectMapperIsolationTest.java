package io.github.astroryan.commerce.shopify.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.astroryan.commerce.shopify.ShopifyApi;
import io.github.astroryan.commerce.shopify.TestApplication;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.product.Product;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ScannedGenericBeanDefinition;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.ReflectionUtils;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The SDK reads and writes Shopify JSON with its own ObjectMapper and leaves the application's
 * ObjectMapper alone, both when it is auto-configured and when {@code io.github.astroryan.commerce.shopify} is scanned.
 */
class ShopifyObjectMapperIsolationTest {

    // A product as a later API version could return it: an enum value and a field this SDK does not know
    private static final String PRODUCT_OF_A_LATER_VERSION = """
        {"data":{"product":{"id":"gid://shopify/Product/108828309","title":"Draft",
          "status":"A_STATUS_ADDED_LATER","fieldAddedLater":{"nested":true},"createdAt":"2026-09-12T08:15:30Z"}}}
        """;

    private static final String[] PROPERTIES = {
        "shopify.api-key=test-api-key",
        "shopify.api-secret-key=test-api-secret",
        "shopify.host-name=test-app.example.com",
        // A setting of the application for its own JSON; the SDK must neither pick it up nor undo it
        "spring.jackson.property-naming-strategy=SNAKE_CASE"
    };

    // @TestConfiguration keeps these classes out of the component scan of TestApplication
    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class AutoConfiguredApplication {
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ApplicationWithItsOwnSdkMapper {
        // What the README tells a consumer to write; this mapper fails on unknown properties
        @Bean(defaultCandidate = false)
        @ShopifyObjectMapper
        ObjectMapper shopifyObjectMapper() {
            return new ObjectMapper().registerModule(new JavaTimeModule());
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ApplicationCode {
        @Bean
        ApplicationService applicationService(ObjectMapper objectMapper) {
            return new ApplicationService(objectMapper);
        }
    }

    record ApplicationService(ObjectMapper objectMapper) {
    }

    record ApplicationDto(String firstName, LocalDate birthDate) {
    }

    private MockWebServer server;
    private String shop;

    @BeforeAll
    static void useHttp() {
        // HttpClientConfig builds http URLs in a test environment
        System.setProperty("test.mode", "true");
    }

    @AfterAll
    static void restore() {
        System.clearProperty("test.mode");
    }

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        shop = "127.0.0.1:" + server.getPort();
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private ConfigurableApplicationContext start(Class<?>... sources) {
        return new SpringApplicationBuilder(sources)
            .web(WebApplicationType.NONE)
            .properties(PROPERTIES)
            .run();
    }

    private void enqueueProductOfALaterVersion() {
        server.enqueue(new MockResponse().setBody(PRODUCT_OF_A_LATER_VERSION).addHeader("Content-Type", "application/json"));
    }

    private void assertSdkToleratesProductOfALaterVersion(ConfigurableApplicationContext context) {
        enqueueProductOfALaterVersion();

        StepVerifier.create(context.getBean(ShopifyApi.class).getProducts().getProduct(shop, "token", "gid://shopify/Product/108828309"))
            .assertNext(product -> {
                assertThat(product.getId().getValue()).isEqualTo("gid://shopify/Product/108828309");
                assertThat(product.getTitle()).isEqualTo("Draft");
                assertThat(product.getStatus()).isNull();
                assertThat(product.getCreatedAt()).isNotNull();
            })
            .expectComplete()
            .verify(Duration.ofSeconds(10));
    }

    // Every SDK bean that holds an ObjectMapper holds the SDK's, not the application's
    private void assertEverySdkBeanHoldsTheSdkMapper(ConfigurableApplicationContext context) {
        ObjectMapper sdkMapper = context.getBean(ShopifyObjectMapper.BEAN_NAME, ObjectMapper.class);
        List<String> holders = new ArrayList<>();
        List<String> withAnotherMapper = new ArrayList<>();

        for (String name : context.getBeanDefinitionNames()) {
            Object bean = context.getBean(name);
            Class<?> type = AopUtils.getTargetClass(bean);
            if (!type.getName().startsWith("io.github.astroryan.commerce.shopify.") || bean instanceof ApplicationService) {
                continue;
            }
            Field field = ReflectionUtils.findField(type, null, ObjectMapper.class);
            if (field != null && !Modifier.isStatic(field.getModifiers())) {
                holders.add(type.getSimpleName());
                if (ReflectionTestUtils.getField(bean, field.getName()) != sdkMapper) {
                    withAnotherMapper.add(type.getName());
                }
            }
        }

        // 68 classes of the SDK hold a mapper: clients, services, OAuth and the webhook processor
        assertThat(holders).hasSizeGreaterThanOrEqualTo(68)
            .contains("GraphQLClient", "RestClientImpl", "ShopifyOAuth", "WebhookProcessor", "ProductService", "RestOrderService");
        assertThat(withAnotherMapper).isEmpty();
    }

    private void assertApplicationMapperIsSpringBoots(ConfigurableApplicationContext context) throws Exception {
        ObjectMapper applicationMapper = context.getBean(ObjectMapper.class);
        ObjectMapper sdkMapper = context.getBean(ShopifyObjectMapper.BEAN_NAME, ObjectMapper.class);

        // The mapper that application code gets by type is the bean of Spring Boot's JacksonAutoConfiguration
        assertThat(context.getBeanNamesForType(ObjectMapper.class, true, false)).contains("jacksonObjectMapper");
        assertThat(applicationMapper).isSameAs(context.getBean("jacksonObjectMapper")).isNotSameAs(sdkMapper);
        assertThat(context.getBean(ApplicationService.class).objectMapper()).isSameAs(applicationMapper);

        // It follows spring.jackson.* of the application
        assertThat(applicationMapper.writeValueAsString(new ApplicationDto("Ada", LocalDate.of(2026, 12, 8))))
            .isEqualTo("{\"first_name\":\"Ada\",\"birth_date\":\"2026-12-08\"}");
        // and it does not have the SDK's settings
        assertThat(applicationMapper.isEnabled(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)).isFalse();

        // The SDK's mapper does not have the application's naming strategy: Shopify's GraphQL names are camelCase
        assertThat(sdkMapper.writeValueAsString(Map.of("firstName", "Ada"))).isEqualTo("{\"firstName\":\"Ada\"}");
        assertThat(sdkMapper.writeValueAsString(new ApplicationDto("Ada", null))).contains("\"firstName\":\"Ada\"");
        assertThat(sdkMapper.isEnabled(DeserializationFeature.READ_UNKNOWN_ENUM_VALUES_AS_NULL)).isTrue();
        assertThat(sdkMapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isFalse();
    }

    @Test
    @DisplayName("Auto-configured: services use the SDK mapper, the application keeps Spring Boot's mapper")
    void autoConfiguredApplication() throws Exception {
        try (ConfigurableApplicationContext context = start(AutoConfiguredApplication.class, ApplicationCode.class)) {
            assertEverySdkBeanHoldsTheSdkMapper(context);
            assertSdkToleratesProductOfALaterVersion(context);
            assertApplicationMapperIsSpringBoots(context);
        }
    }

    @Test
    @DisplayName("Component-scanned: services use the SDK mapper, the application keeps Spring Boot's mapper")
    void componentScannedApplication() throws Exception {
        // TestApplication is a @SpringBootApplication in io.github.astroryan.commerce.shopify: it scans the SDK's @Service classes
        try (ConfigurableApplicationContext context = start(TestApplication.class, ApplicationCode.class)) {
            assertThat(context.getBeanFactory().getBeanDefinition("productService"))
                .as("ProductService comes from the component scan, not from the auto-configuration")
                .isInstanceOf(ScannedGenericBeanDefinition.class);

            assertEverySdkBeanHoldsTheSdkMapper(context);
            assertSdkToleratesProductOfALaterVersion(context);
            assertApplicationMapperIsSpringBoots(context);
        }
    }

    @Test
    @DisplayName("An application replaces the SDK mapper on purpose with a bean of the same name and qualifier")
    void applicationReplacesSdkMapper() throws Exception {
        try (ConfigurableApplicationContext context = start(ApplicationWithItsOwnSdkMapper.class, ApplicationCode.class)) {
            ObjectMapper sdkMapper = context.getBean(ShopifyObjectMapper.BEAN_NAME, ObjectMapper.class);
            assertThat(sdkMapper.isEnabled(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)).isTrue();

            // The services now read with the application's replacement, which is strict
            enqueueProductOfALaterVersion();
            StepVerifier.create(context.getBean(ShopifyApi.class).getProducts().getProduct(shop, "token", "gid://shopify/Product/108828309"))
                .expectError(ShopifyApiException.class)
                .verify(Duration.ofSeconds(10));

            // The replacement is not the application's mapper either
            assertThat(context.getBean(ObjectMapper.class)).isSameAs(context.getBean("jacksonObjectMapper")).isNotSameAs(sdkMapper);
            assertThat(context.getBean(ApplicationService.class).objectMapper()).isNotSameAs(sdkMapper);
        }
    }
}
