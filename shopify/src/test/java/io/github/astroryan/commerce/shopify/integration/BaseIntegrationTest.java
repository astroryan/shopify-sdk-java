package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.ShopifyApi;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Base class for integration tests using MockWebServer.
 * The SDK runs with its real HTTP clients; only Shopify is replaced by the mock server.
 * Nothing here calls a real shop.
 */
@SpringBootTest(classes = BaseIntegrationTest.ConsumerApplication.class, webEnvironment = SpringBootTest.WebEnvironment.NONE)
@TestPropertySource(properties = {
    "shopify.api-key=test-api-key",
    "shopify.api-secret-key=test-api-secret",
    "shopify.scopes=read_products,write_products,read_orders,write_orders",
    "shopify.host-name=test-app.example.com",
    "shopify.api-version=2026-10"
})
@Tag("integration")
public abstract class BaseIntegrationTest {

    protected static final String API_VERSION = "2026-10";
    protected static final String ACCESS_TOKEN = "test-access-token";
    protected static final String ADMIN_GRAPHQL_PATH = "/admin/api/" + API_VERSION + "/graphql.json";
    protected static final Duration TIMEOUT = Duration.ofSeconds(10);

    /**
     * An application as a consumer of the SDK writes it: auto-configuration only, no component
     * scanning of {@code io.github.astroryan.commerce.shopify}. All SDK beans come from ShopifyAutoConfiguration.
     * It is a @TestConfiguration so that the component scan of TestApplication does not pick it up.
     */
    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ConsumerApplication {
    }

    protected MockWebServer mockWebServer;

    /** The shop argument of the SDK calls: the address of the mock server. */
    protected String shop;

    @Autowired
    protected ShopifyApi shopifyApi;

    @Autowired
    protected ObjectMapper objectMapper;

    @BeforeAll
    static void useHttp() {
        // The SDK's clients build http URLs in a test environment; the integrationTest task sets this too
        System.setProperty("test.mode", "true");
    }

    @BeforeEach
    void startMockWebServer() throws IOException {
        // A server per test, so that no queued response or recorded request leaks into the next test
        mockWebServer = new MockWebServer();
        mockWebServer.start();
        // The IP address: resolving the host name of the mock server can take seconds
        shop = "127.0.0.1:" + mockWebServer.getPort();
    }

    @AfterEach
    void stopMockWebServer() throws IOException {
        mockWebServer.shutdown();
    }

    protected void enqueueJson(String body) {
        mockWebServer.enqueue(new MockResponse()
            .setBody(body)
            .addHeader("Content-Type", "application/json"));
    }

    /** Queues a response fixture from {@code src/test/resources/fixtures}. */
    protected void enqueueFixture(String name) {
        enqueueJson(fixture(name));
    }

    protected String fixture(String name) {
        try (InputStream in = getClass().getResourceAsStream("/fixtures/" + name)) {
            assertThat(in).as("fixture %s", name).isNotNull();
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read fixture " + name, e);
        }
    }

    /** The next request the mock server received; fails when the SDK sent none. */
    protected RecordedRequest takeRequest() throws InterruptedException {
        RecordedRequest request = mockWebServer.takeRequest(2, TimeUnit.SECONDS);
        assertThat(request).as("a request to the mock server").isNotNull();
        return request;
    }

    /** The next request, checked to be an Admin GraphQL call to the configured API version. */
    protected JsonNode takeAdminGraphQLRequest() throws Exception {
        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo(ADMIN_GRAPHQL_PATH);
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo(ACCESS_TOKEN);
        return json(request);
    }

    protected JsonNode json(RecordedRequest request) throws IOException {
        return objectMapper.readTree(request.getBody().readUtf8());
    }

    /** The GraphQL document of a request body with whitespace collapsed, so that assertions do not depend on layout. */
    protected String query(JsonNode graphQLBody) {
        return graphQLBody.path("query").asText().replaceAll("\\s+", " ").trim();
    }
}
