package io.github.astroryan.commerce.shopify.client.rest;

import io.github.astroryan.commerce.shopify.client.HttpClientConfig;
import io.github.astroryan.commerce.shopify.config.JacksonConfiguration;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Wire-level tests of the REST client against a local mock server.
 */
class RestClientImplTest {

    private MockWebServer server;
    private String shop;

    @BeforeAll
    static void useHttp() {
        // RestClientImpl builds http URLs for a host:port shop in a test environment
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
        // The IP address: resolving the host name of the mock server can take seconds
        shop = "127.0.0.1:" + server.getPort();
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private RestClientImpl client(ApiVersion apiVersion) {
        ShopifyAuthContext context = ShopifyAuthContext.builder()
            .apiKey("key")
            .apiSecretKey("secret")
            .scopes(List.of("read_products"))
            .hostName("app.example.com")
            .apiVersion(apiVersion)
            .build();
        return new RestClientImpl(new HttpClientConfig(), new JacksonConfiguration().objectMapper(), context);
    }

    private MockResponse json(String body) {
        return new MockResponse().setBody(body).addHeader("Content-Type", "application/json");
    }

    @Test
    @DisplayName("Should send requests to the configured API version")
    void sendsToConfiguredApiVersion() throws InterruptedException {
        server.enqueue(json("{\"locations\":[]}"));
        server.enqueue(json("{\"locations\":[]}"));

        client(ApiVersion.JULY_26).get(shop, "token", "/locations.json", Map.of("limit", 5)).block(Duration.ofSeconds(5));
        client(ApiVersion.OCTOBER_26).get(shop, "token", "locations.json", null).block(Duration.ofSeconds(5));

        RecordedRequest first = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(first.getPath()).isEqualTo("/admin/api/2026-07/locations.json?limit=5");
        assertThat(first.getHeader("X-Shopify-Access-Token")).isEqualTo("token");
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).isEqualTo("/admin/api/2026-10/locations.json");
    }

    @Test
    @DisplayName("Should send a request again after the time Retry-After gives")
    void honoursRetryAfter() throws InterruptedException {
        // Longer than the one second the client waits without the header
        server.enqueue(new MockResponse().setResponseCode(429).addHeader("Retry-After", "1.3"));
        server.enqueue(json("{\"inventory_level\":{\"available\":4}}"));

        Duration elapsed = StepVerifier.create(
                client(ApiVersion.OCTOBER_26).post(shop, "token", "/inventory_levels/set.json", Map.of("available", 4)))
            .assertNext(response -> assertThat(response.path("inventory_level").path("available").asInt()).isEqualTo(4))
            .verifyComplete();

        // A lower bound only; RestClientRetryPolicyTest asserts the exact delays in virtual time
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1250));
        assertThat(server.getRequestCount()).isEqualTo(2);
        RecordedRequest first = server.takeRequest(1, TimeUnit.SECONDS);
        RecordedRequest second = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(second.getMethod()).isEqualTo("POST");
        assertThat(second.getPath()).isEqualTo(first.getPath());
        assertThat(second.getBody().readUtf8()).isEqualTo(first.getBody().readUtf8()).contains("\"available\":4");
    }

    @Test
    @DisplayName("Should not send a request again after a server error")
    void doesNotRetryServerErrors() {
        server.enqueue(new MockResponse().setResponseCode(500));

        StepVerifier.create(client(ApiVersion.OCTOBER_26).post(shop, "token", "/orders.json", Map.of()))
            .expectError()
            .verify(Duration.ofSeconds(5));

        assertThat(server.getRequestCount()).isEqualTo(1);
    }
}
