package io.github.astroryan.commerce.shopify.integration;

import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import okhttp3.mockwebserver.MockResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.test.StepVerifier;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Rate limit handling of the real GraphQL and REST clients against the mock server:
 * HTTP 429 with and without Retry-After, and the THROTTLED error of the GraphQL cost limit.
 *
 * These tests show over HTTP what is sent again and how often. Where they look at the clock it is
 * a lower bound only: a retry cannot come earlier than its delay, however slow the machine is, and
 * the delays that Shopify dictates are chosen longer than the client's own one second, so the
 * lower bound shows that they were used. The exact delays are asserted in virtual time by
 * GraphQLRetryPolicyTest and RestClientRetryPolicyTest.
 */
@DisplayName("Throttling Integration Tests")
public class ThrottlingIntegrationTest extends BaseIntegrationTest {

    private static final String SHOP_QUERY = "{ shop { name } }";
    private static final String SHOP_RESPONSE = "{\"data\":{\"shop\":{\"name\":\"Snowdevil\"}}}";

    private MockResponse tooManyRequests() {
        return new MockResponse()
            .setResponseCode(429)
            .addHeader("Content-Type", "application/json")
            .setBody("{\"errors\":\"Exceeded 2 calls per second for api client. Reduce request rates to resume uninterrupted service.\"}");
    }

    @Test
    @DisplayName("Should retry a THROTTLED GraphQL request after the cost bucket has refilled")
    void testThrottledWithCost() throws Exception {
        // requestedQueryCost 190, currentlyAvailable 60, restoreRate 100 per second: 1.3 seconds
        String throttled = fixture("admin-graphql/errors/throttled.json")
            .replace("\"requestedQueryCost\": 100", "\"requestedQueryCost\": 190");
        assertThat(throttled).contains("\"requestedQueryCost\": 190");
        enqueueJson(throttled);
        enqueueJson(SHOP_RESPONSE);

        Duration elapsed = StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, SHOP_QUERY))
            .assertNext(response -> {
                assertThat(response.hasErrors()).isFalse();
                assertThat(response.getData().path("shop").path("name").asText()).isEqualTo("Snowdevil");
            })
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1250));
        // The retry is the same request
        assertThat(takeAdminGraphQLRequest()).isEqualTo(takeAdminGraphQLRequest());
    }

    @Test
    @DisplayName("Should wait one second when a THROTTLED response has no cost data")
    void testThrottledWithoutCost() {
        enqueueFixture("admin-graphql/errors/throttled-without-cost.json");
        enqueueJson(SHOP_RESPONSE);

        Duration elapsed = StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, SHOP_QUERY))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(950));
    }

    @Test
    @DisplayName("Should give up after three retries and report the THROTTLED error")
    void testThrottledUntilRetriesRunOut() {
        // currentlyAvailable 99 of 100 requested: each wait is 10 milliseconds
        String throttled = fixture("admin-graphql/errors/throttled.json").replace("\"currentlyAvailable\": 60", "\"currentlyAvailable\": 99");
        for (int i = 0; i < 5; i++) {
            enqueueJson(throttled);
        }

        StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, SHOP_QUERY))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ShopifyGraphQLException.class).hasMessageContaining("Throttled");
                assertThat(((ShopifyGraphQLException) error).getErrors().get(0).getExtensions()).contains("THROTTLED");
            })
            .verify(TIMEOUT);

        // The request and three retries
        assertThat(mockWebServer.getRequestCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("Should not retry MAX_COST_EXCEEDED")
    void testMaxCostExceededIsNotRetried() {
        enqueueFixture("admin-graphql/errors/max-cost-exceeded.json");

        StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, SHOP_QUERY))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ShopifyGraphQLException.class).hasMessageContaining("exceeds the single query max cost limit");
                assertThat(((ShopifyGraphQLException) error).getErrors().get(0).getExtensions()).contains("MAX_COST_EXCEEDED");
            })
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should not retry INTERNAL_SERVER_ERROR in a 200 response")
    void testInternalServerErrorInBodyIsNotRetried() {
        enqueueJson("""
            {"errors":[{"message":"Internal error. Looks like something went wrong on our end.",
              "extensions":{"code":"INTERNAL_SERVER_ERROR","requestId":"1b355a21-7117-44c5-8d8b-8948082f40a8"}}]}
            """);

        StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, SHOP_QUERY))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ShopifyGraphQLException.class).hasMessageContaining("Internal error");
                assertThat(((ShopifyGraphQLException) error).getErrors().get(0).getExtensions()).contains("INTERNAL_SERVER_ERROR");
            })
            .verify(TIMEOUT);

        // The request may have been processed: only THROTTLED is sent again
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should retry a GraphQL request after an HTTP 502, one second later")
    void testGraphQLServerErrorIsRetried() {
        mockWebServer.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        enqueueJson(SHOP_RESPONSE);

        Duration elapsed = StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, SHOP_QUERY))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(950));
    }

    @Test
    @DisplayName("Should wait as long as Retry-After says after a GraphQL 429")
    void testGraphQLTooManyRequestsWithRetryAfter() {
        mockWebServer.enqueue(tooManyRequests().addHeader("Retry-After", "1.3"));
        enqueueJson(SHOP_RESPONSE);

        Duration elapsed = StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, SHOP_QUERY))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1250));
    }

    @Test
    @DisplayName("Should back off one second after a GraphQL 429 without Retry-After")
    void testGraphQLTooManyRequestsWithoutRetryAfter() {
        mockWebServer.enqueue(tooManyRequests());
        enqueueJson(SHOP_RESPONSE);

        Duration elapsed = StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, SHOP_QUERY))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(950));
    }

    @Test
    @DisplayName("Should wait as long as Retry-After says after a REST 429, also for a write")
    void testRestTooManyRequestsWithRetryAfter() throws Exception {
        // Shopify sends the seconds as a decimal
        mockWebServer.enqueue(tooManyRequests().addHeader("Retry-After", "1.3"));
        enqueueJson("{\"inventory_level\":{\"inventory_item_id\":808950810,\"location_id\":655441491,\"available\":6,\"updated_at\":\"2026-12-08T09:00:00-05:00\",\"admin_graphql_api_id\":\"gid://shopify/InventoryLevel/655441491?inventory_item_id=808950810\"}}");

        Duration elapsed = StepVerifier.create(shopifyApi.getInventory()
                .adjustInventoryLevel(shop, ACCESS_TOKEN, "808950810", "655441491", 5))
            .assertNext(level -> assertThat(level.getAvailable()).isEqualTo(6))
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1250));
        // Both attempts are the same POST
        String first = takeRequest().getBody().readUtf8();
        String second = takeRequest().getBody().readUtf8();
        assertThat(second).isEqualTo(first).contains("\"available_adjustment\":5");
    }

    @Test
    @DisplayName("Should wait one second after a REST 429 without Retry-After")
    void testRestTooManyRequestsWithoutRetryAfter() {
        mockWebServer.enqueue(tooManyRequests());
        enqueueJson("{\"locations\":[]}");

        Duration elapsed = StepVerifier.create(shopifyApi.getLocations().getLocations(shop, ACCESS_TOKEN))
            .assertNext(locations -> assertThat(locations).isEmpty())
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(950));
    }

    @Test
    @DisplayName("Should report a REST 429 as ShopifyApiException when it does not stop")
    void testRestTooManyRequestsUntilRetriesRunOut() {
        for (int i = 0; i < 5; i++) {
            mockWebServer.enqueue(tooManyRequests().addHeader("Retry-After", "0.01"));
        }

        StepVerifier.create(shopifyApi.getLocations().getLocations(shop, ACCESS_TOKEN))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ShopifyApiException.class);
                assertThat(error.getCause()).isInstanceOf(WebClientResponseException.TooManyRequests.class);
            })
            .verify(TIMEOUT);

        // The request and three retries
        assertThat(mockWebServer.getRequestCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("Should not retry a REST server error")
    void testRestServerErrorIsNotRetried() {
        mockWebServer.enqueue(new MockResponse().setResponseCode(503).setBody("{\"errors\":\"Service Unavailable\"}"));

        StepVerifier.create(shopifyApi.getLocations().getLocations(shop, ACCESS_TOKEN))
            .expectError(ShopifyApiException.class)
            .verify(TIMEOUT);

        // A write could have been processed, so the REST client retries nothing but 429
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }
}
