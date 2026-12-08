package com.shopify.sdk.client.graphql;

import com.shopify.sdk.client.HttpClientConfig;
import com.shopify.sdk.config.JacksonConfiguration;
import com.shopify.sdk.config.ShopifyAuthContext;
import com.shopify.sdk.exception.ShopifyGraphQLException;
import com.shopify.sdk.model.common.ApiVersion;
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
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Wire-level tests of the GraphQL client against a local mock server.
 */
class GraphQLClientTest {

    private static final String OK_BODY = "{\"data\":{\"shop\":{\"name\":\"Test Shop\"}}}";
    private static final String THROTTLED_BODY = """
        {"errors":[{"message":"Throttled","extensions":{"code":"THROTTLED"}}],
         "extensions":{"cost":{"requestedQueryCost":100,"actualQueryCost":null,
           "throttleStatus":{"maximumAvailable":2000.0,"currentlyAvailable":50,"restoreRate":100.0}}}}
        """;

    private MockWebServer server;
    private GraphQLClient client;
    private ShopifyAuthContext context;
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
        // The IP address: resolving the host name of the mock server can take seconds
        shop = "127.0.0.1:" + server.getPort();
        context = ShopifyAuthContext.builder()
            .apiKey("key")
            .apiSecretKey("secret")
            .scopes(List.of("read_products"))
            .hostName("app.example.com")
            .apiVersion(ApiVersion.JANUARY_26)
            .build();
        client = new GraphQLClient(new HttpClientConfig(), new JacksonConfiguration().objectMapper());
    }

    @AfterEach
    void tearDown() throws IOException {
        server.shutdown();
    }

    private MockResponse json(String body) {
        return new MockResponse().setBody(body).addHeader("Content-Type", "application/json");
    }

    @Test
    @DisplayName("Should send Admin requests to the configured API version")
    void sendsToConfiguredApiVersion() throws InterruptedException {
        server.enqueue(json(OK_BODY));

        StepVerifier.create(client.query(context, shop, "token", "{ shop { name } }"))
            .assertNext(response -> assertThat(response.getData().path("shop").path("name").asText()).isEqualTo("Test Shop"))
            .verifyComplete();

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-01/graphql.json");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo("token");
    }

    @Test
    @DisplayName("Should reuse the connection for consecutive requests")
    void reusesConnection() throws InterruptedException {
        server.enqueue(json(OK_BODY));
        server.enqueue(json(OK_BODY));

        client.query(context, shop, "token", "{ shop { name } }").block(Duration.ofSeconds(5));
        client.query(context, shop, "token", "{ shop { name } }").block(Duration.ofSeconds(5));

        // The sequence number counts the requests on one connection
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getSequenceNumber()).isEqualTo(0);
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getSequenceNumber()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should retry a throttled request after the cost bucket has refilled")
    void retriesThrottledRequest() {
        server.enqueue(json(THROTTLED_BODY));
        server.enqueue(json(OK_BODY));

        // (requested 100 - available 50) / restore rate 100 per second = 0.5 seconds
        Duration elapsed = StepVerifier.create(client.query(context, shop, "token", "{ shop { name } }"))
            .assertNext(response -> assertThat(response.hasErrors()).isFalse())
            .verifyComplete();

        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isBetween(Duration.ofMillis(450), Duration.ofMillis(950));
    }

    @Test
    @DisplayName("Should wait as long as Retry-After says after a 429")
    void honoursRetryAfter() {
        server.enqueue(new MockResponse().setResponseCode(429).addHeader("Retry-After", "0.3"));
        server.enqueue(json(OK_BODY));

        // Without the header the first retry would wait one second
        Duration elapsed = StepVerifier.create(client.query(context, shop, "token", "{ shop { name } }"))
            .expectNextCount(1)
            .verifyComplete();

        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isBetween(Duration.ofMillis(250), Duration.ofMillis(950));
    }

    @Test
    @DisplayName("Should not retry a GraphQL error that is not a throttle")
    void doesNotRetryOtherErrors() {
        server.enqueue(json("{\"errors\":[{\"message\":\"Field 'x' doesn't exist on type 'Shop'\"}]}"));

        StepVerifier.create(client.query(context, shop, "token", "{ shop { x } }"))
            .expectError(ShopifyGraphQLException.class)
            .verify(Duration.ofSeconds(5));

        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should report the GraphQL error when a request stays throttled")
    void reportsThrottleWhenRetriesRunOut() {
        // One request and three retries, each waiting the minimum of the bucket refill
        String throttledNow = THROTTLED_BODY.replace("\"currentlyAvailable\":50", "\"currentlyAvailable\":99");
        for (int i = 0; i < 4; i++) {
            server.enqueue(json(throttledNow));
        }

        StepVerifier.create(client.query(context, shop, "token", "{ shop { name } }"))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyGraphQLException.class)
                .hasMessageContaining("Throttled"))
            .verify(Duration.ofSeconds(5));

        assertThat(server.getRequestCount()).isEqualTo(4);
    }
}
