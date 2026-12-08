package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import io.github.astroryan.commerce.shopify.model.order.Order;
import io.github.astroryan.commerce.shopify.model.product.Product;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Integration tests for Shopify SDK using MockWebServer.
 * Tests real HTTP interactions with mocked responses, through {@code ShopifyApi} and the real HTTP clients.
 */
@DisplayName("Shopify API Integration Tests")
@Timeout(value = 30, unit = TimeUnit.SECONDS)  // Class-level timeout
public class ShopifyApiIntegrationTest extends BaseIntegrationTest {

    @Test
    @DisplayName("Should successfully fetch products via GraphQL")
    void testGraphQLProductQuery() throws Exception {
        // Given
        enqueueFixture("admin-graphql/products/products-page-1.json");

        // When
        StepVerifier.create(shopifyApi.getProducts().getProducts(shop, ACCESS_TOKEN, 10, null, null))
            .assertNext(productConnection -> {
                assertThat(productConnection.getEdges()).hasSize(2);

                Product product = productConnection.getEdges().get(0).getNode();
                assertThat(product.getId().getValue()).isEqualTo("gid://shopify/Product/20995642");
                assertThat(product.getTitle()).isEqualTo("Element");
                assertThat(product.getHandle()).isEqualTo("element");
                assertThat(product.getVendor()).isEqualTo("Arbor");
                assertThat(product.getTags()).containsExactly("winter");
            })
            .expectComplete()
            .verify(TIMEOUT);

        // Then: one POST to the Admin GraphQL endpoint of the configured API version
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/graphql.json");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo(ACCESS_TOKEN);
        assertThat(request.getHeader("Content-Type")).startsWith("application/json");
        assertThat(request.getHeader("User-Agent")).isNotBlank();

        JsonNode body = json(request);
        assertThat(query(body)).startsWith("query getProducts(");
        assertThat(body.path("variables").path("first").asInt()).isEqualTo(10);
        assertThat(body.path("variables").has("after")).isFalse();
    }

    @Test
    @DisplayName("Should send REST requests to the configured API version")
    void testRestOrderQuery() throws Exception {
        // Given
        enqueueFixture("rest/orders.json");

        // When
        StepVerifier.create(shopifyApi.getRestOrders().getOrders(shop, ACCESS_TOKEN, 25, "any", null))
            .assertNext(orders -> {
                assertThat(orders).hasSize(1);

                // RestOrderService maps REST JSON to the GraphQL-shaped Order: fields whose REST and
                // GraphQL names are equal are filled. The others are a known defect, asserted in
                // ShopifyApiMockIntegrationTest "Should successfully fetch orders via REST API".
                Order order = orders.get(0);
                assertThat(order.getId().getValue()).isEqualTo("450789469");
                assertThat(order.getName()).isEqualTo("#1001");
                assertThat(order.getEmail()).isEqualTo("bob.norman@mail.example.com");
                assertThat(order.getConfirmed()).isTrue();
            })
            .expectComplete()
            .verify(TIMEOUT);

        // Then: one version prefix, the access token header, and the filters as query parameters
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getRequestUrl().encodedPath()).isEqualTo("/admin/api/2026-10/orders.json");
        assertThat(request.getRequestUrl().queryParameter("limit")).isEqualTo("25");
        assertThat(request.getRequestUrl().queryParameter("status")).isEqualTo("any");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo(ACCESS_TOKEN);
    }

    @Test
    @DisplayName("Should handle rate limiting correctly")
    void testRateLimiting() {
        // Given - first response is a 429 that asks to wait 1.3 seconds
        mockWebServer.enqueue(new MockResponse()
            .setBody("{\"errors\":\"Exceeded 2 calls per second for api client. Reduce request rates to resume uninterrupted service.\"}")
            .addHeader("Content-Type", "application/json")
            .addHeader("Retry-After", "1.3")
            .setResponseCode(429));
        enqueueFixture("admin-graphql/products/products-page-2.json");

        // When
        Duration elapsed = StepVerifier.create(shopifyApi.getProducts().getProducts(shop, ACCESS_TOKEN, 10, null, null))
            .assertNext(productConnection -> assertThat(productConnection.getEdges()).hasSize(1))
            .expectComplete()
            .verify(TIMEOUT);

        // Then - one retry, not before the time Retry-After asks for (without the header the wait would be 1 second).
        // A lower bound only; GraphQLRetryPolicyTest asserts the exact delay in virtual time.
        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(1250));
    }

    @Test
    @DisplayName("Should handle API errors gracefully")
    void testApiErrorHandling() {
        // Given - Shopify answers a document that fails validation with 200 and top-level errors
        enqueueFixture("admin-graphql/errors/validation-error.json");

        // When & Then
        StepVerifier.create(shopifyApi.getProducts().getProducts(shop, ACCESS_TOKEN, 10, null, null))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ShopifyGraphQLException.class)
                    .isInstanceOf(ShopifyApiException.class)
                    .hasMessageContaining("Field 'invalidField' doesn't exist on type 'Product'");
                ShopifyGraphQLException.GraphQLError graphQLError = ((ShopifyGraphQLException) error).getErrors().get(0);
                assertThat(graphQLError.getExtensions()).contains("undefinedField");
                assertThat(graphQLError.getLocations().get(0).getLine()).isEqualTo(5);
            })
            .verify(TIMEOUT);

        // A validation error is final: no retry
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should handle network timeouts")
    void testNetworkTimeout() {
        // Given - Delayed response to trigger timeout
        mockWebServer.enqueue(new MockResponse()
            .setBody("{}")
            .setBodyDelay(6, TimeUnit.SECONDS));  // Delay longer than client timeout

        // When & Then
        StepVerifier.create(shopifyApi.getProducts().getProducts(shop, ACCESS_TOKEN, 10, null, null))
            .expectErrorMatches(throwable -> {
                // Check various timeout-related errors
                String message = throwable.getMessage();
                Throwable cause = throwable.getCause();
                return throwable instanceof java.util.concurrent.TimeoutException ||
                       (cause != null && cause instanceof java.util.concurrent.TimeoutException) ||
                       (message != null && (message.contains("timeout") || message.contains("Timeout"))) ||
                       throwable instanceof io.netty.handler.timeout.ReadTimeoutException ||
                       (cause != null && cause instanceof io.netty.handler.timeout.ReadTimeoutException);
            })
            .verify(Duration.ofSeconds(10)); // Give more time for the test to detect timeout
    }
}
