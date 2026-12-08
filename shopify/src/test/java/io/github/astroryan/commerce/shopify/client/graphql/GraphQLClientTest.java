package io.github.astroryan.commerce.shopify.client.graphql;

import io.github.astroryan.commerce.shopify.client.HttpClientConfig;
import io.github.astroryan.commerce.shopify.config.JacksonConfiguration;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import io.github.astroryan.commerce.shopify.exception.ShopifyHttpException;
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

    // The delays themselves are asserted in virtual time by GraphQLRetryPolicyTest. The tests here
    // show over HTTP what is sent and how often; where they look at the clock, it is a lower bound
    // only, which a slow machine cannot break.

    @Test
    @DisplayName("Should retry a throttled request after the cost bucket has refilled")
    void retriesThrottledRequest() throws InterruptedException {
        server.enqueue(json(THROTTLED_BODY));
        server.enqueue(json(OK_BODY));

        // (requested 100 - available 50) / restore rate 100 per second = 0.5 seconds
        Duration elapsed = StepVerifier.create(client.query(context, shop, "token", "{ shop { name } }"))
            .assertNext(response -> assertThat(response.hasErrors()).isFalse())
            .verifyComplete();

        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(450));
        // The retry is the same request
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8())
            .isEqualTo(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8());
    }

    @Test
    @DisplayName("Should wait as long as Retry-After says after a 429")
    void honoursRetryAfter() {
        // Longer than the one second the client waits without the header
        server.enqueue(new MockResponse().setResponseCode(429).addHeader("Retry-After", "1.3"));
        server.enqueue(json(OK_BODY));

        Duration elapsed = StepVerifier.create(client.query(context, shop, "token", "{ shop { name } }"))
            .expectNextCount(1)
            .verifyComplete();

        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1250));
    }

    private static final String PRODUCT_CREATE = """
        mutation productCreate($product: ProductCreateInput!) {
            productCreate(product: $product) { product { id } userErrors { field message } }
        }
        """;
    private static final String INVENTORY_ADJUST = """
        mutation inventoryAdjustQuantities($input: InventoryAdjustQuantitiesInput!, $idempotencyKey: String!) {
            inventoryAdjustQuantities(input: $input) @idempotent(key: $idempotencyKey) {
                inventoryAdjustmentGroup { id } userErrors { field message }
            }
        }
        """;

    @Test
    @DisplayName("Should send a mutation once when the answer is a 502, and pass the error on")
    void doesNotReplayMutationAfterServerError() throws InterruptedException {
        // Shopify may have created the product before the gateway failed
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json("{\"data\":{\"productCreate\":{\"product\":{\"id\":\"gid://shopify/Product/2\"},\"userErrors\":[]}}}"));

        StepVerifier.create(client.query(context, shop, "token", PRODUCT_CREATE, Map.of("product", Map.of("title", "Socks"))))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ShopifyHttpException.class);
                assertThat(((ShopifyHttpException) error).getStatusCode()).isEqualTo(502);
            })
            .verify(Duration.ofSeconds(10));

        // Not a second productCreate: a retry would have been sent within the backoff of one second
        assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull();
        assertThat(server.takeRequest(1500, TimeUnit.MILLISECONDS)).isNull();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should send a query again when the answer is a 502")
    void retriesQueryAfterServerError() {
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json(OK_BODY));

        StepVerifier.create(client.query(context, shop, "token", "query { shop { name } }"))
            .assertNext(response -> assertThat(response.getData().path("shop").path("name").asText()).isEqualTo("Test Shop"))
            .expectComplete()
            .verify(Duration.ofSeconds(10));

        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should send a mutation with an idempotency key again after a 502, with the same key")
    void retriesIdempotentMutationAfterServerError() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json("{\"data\":{\"inventoryAdjustQuantities\":{\"inventoryAdjustmentGroup\":{\"id\":\"gid://shopify/InventoryAdjustmentGroup/1\"},\"userErrors\":[]}}}"));
        Map<String, Object> variables = Map.of(
            "input", Map.of("name", "available", "reason", "correction", "changes", List.of()),
            "idempotencyKey", "3f6c1f0e-9d53-4a52-a7d1-1c0a8f2b6c11");

        StepVerifier.create(client.query(context, shop, "token", INVENTORY_ADJUST, variables))
            .assertNext(response -> assertThat(response.hasErrors()).isFalse())
            .expectComplete()
            .verify(Duration.ofSeconds(10));

        assertThat(server.getRequestCount()).isEqualTo(2);
        String first = server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8();
        String second = server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8();
        assertThat(first).contains("\"idempotencyKey\":\"3f6c1f0e-9d53-4a52-a7d1-1c0a8f2b6c11\"");
        assertThat(second).isEqualTo(first);
    }

    @Test
    @DisplayName("Should not send a mutation again after a 502 when its idempotency key has no value")
    void doesNotReplayMutationWithoutKeyValue() {
        server.enqueue(new MockResponse().setResponseCode(503));
        java.util.HashMap<String, Object> variables = new java.util.HashMap<>();
        variables.put("input", Map.of());
        variables.put("idempotencyKey", null);

        StepVerifier.create(client.query(context, shop, "token", INVENTORY_ADJUST, variables))
            .expectError(ShopifyHttpException.class)
            .verify(Duration.ofSeconds(10));

        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should send a mutation again after a 429: Shopify did not process it")
    void retriesMutationAfterTooManyRequests() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(429).addHeader("Retry-After", "0.1"));
        server.enqueue(json("{\"data\":{\"productCreate\":{\"product\":{\"id\":\"gid://shopify/Product/2\"},\"userErrors\":[]}}}"));

        StepVerifier.create(client.query(context, shop, "token", PRODUCT_CREATE, Map.of("product", Map.of("title", "Socks"))))
            .assertNext(response -> assertThat(response.getData().path("productCreate").path("product").path("id").asText())
                .isEqualTo("gid://shopify/Product/2"))
            .expectComplete()
            .verify(Duration.ofSeconds(10));

        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8())
            .isEqualTo(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8());
    }

    @Test
    @DisplayName("Should send a throttled mutation again: THROTTLED means it was not processed")
    void retriesThrottledMutation() {
        server.enqueue(json(THROTTLED_BODY.replace("\"currentlyAvailable\":50", "\"currentlyAvailable\":99")));
        server.enqueue(json("{\"data\":{\"productCreate\":{\"product\":{\"id\":\"gid://shopify/Product/2\"},\"userErrors\":[]}}}"));

        StepVerifier.create(client.query(context, shop, "token", PRODUCT_CREATE, Map.of("product", Map.of("title", "Socks"))))
            .expectNextCount(1)
            .expectComplete()
            .verify(Duration.ofSeconds(10));

        assertThat(server.getRequestCount()).isEqualTo(2);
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
