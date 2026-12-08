package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyHttpException;
import io.github.astroryan.commerce.shopify.model.billing.input.UsageRecordInput;
import io.github.astroryan.commerce.shopify.service.inventory.InventoryService.InventoryChange;
import io.github.astroryan.commerce.shopify.service.product.ProductInput;
import okhttp3.mockwebserver.MockResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A response that leaves open whether Shopify processed the request (here an HTTP 502) must not
 * make the client send a mutation a second time, unless the mutation carries an idempotency key.
 * A 429 says that the request was not processed, so every operation is sent again after it.
 */
@DisplayName("Mutation Replay Integration Tests")
public class MutationReplayIntegrationTest extends BaseIntegrationTest {

    private MockResponse badGateway() {
        return new MockResponse().setResponseCode(502).setBody("Bad Gateway");
    }

    private static ShopifyHttpException httpFailure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof ShopifyHttpException) {
                return (ShopifyHttpException) cause;
            }
        }
        throw new AssertionError("No ShopifyHttpException in the causes of " + error, error);
    }

    private ProductInput productInput() {
        return ProductInput.builder().title("Burton Custom Freestyle 151").build();
    }

    @Test
    @DisplayName("Should send productCreate once when the answer is a 502, and report the error")
    void testMutationIsNotReplayedAfterServerError() throws Exception {
        mockWebServer.enqueue(badGateway());
        // Would be the answer to a second send
        enqueueFixture("admin-graphql/products/product-create.json");

        StepVerifier.create(shopifyApi.getProducts().createProduct(shop, ACCESS_TOKEN, productInput()))
            .expectErrorSatisfies(error -> assertThat(httpFailure(error).getStatusCode()).isEqualTo(502))
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
        assertThat(query(takeAdminGraphQLRequest())).startsWith("mutation").contains("productCreate(");
    }

    @Test
    @DisplayName("Should send a query again when the answer is a 502")
    void testQueryIsRetriedAfterServerError() throws Exception {
        mockWebServer.enqueue(badGateway());
        enqueueFixture("admin-graphql/products/product.json");

        StepVerifier.create(shopifyApi.getProducts().getProduct(shop, ACCESS_TOKEN, "gid://shopify/Product/108828309"))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        JsonNode first = takeAdminGraphQLRequest();
        assertThat(query(first)).startsWith("query");
        assertThat(takeAdminGraphQLRequest()).isEqualTo(first);
    }

    @Test
    @DisplayName("Should send an inventory adjustment again after a 502, with the same idempotency key")
    void testIdempotentDirectiveMutationIsRetriedAfterServerError() throws Exception {
        mockWebServer.enqueue(badGateway());
        enqueueFixture("admin-graphql/inventory/inventory-adjust-quantities.json");

        List<InventoryChange> changes = List.of(InventoryChange.builder()
            .inventoryItemId("gid://shopify/InventoryItem/30322695")
            .locationId("gid://shopify/Location/124656943")
            .delta(-4)
            .build());

        StepVerifier.create(shopifyApi.getInventory().adjustInventoryQuantities(shop, ACCESS_TOKEN, "available", "correction", changes))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        JsonNode first = takeAdminGraphQLRequest();
        JsonNode second = takeAdminGraphQLRequest();
        assertThat(query(first)).contains("@idempotent(key: $idempotencyKey)");
        assertThat(first.path("variables").path("idempotencyKey").asText()).isNotBlank();
        // The whole request is the same, and with it the key that lets Shopify recognise the repetition
        assertThat(second).isEqualTo(first);
    }

    @Test
    @DisplayName("Should send a usage record again after a 502, with the same idempotency key")
    void testIdempotencyKeyArgumentMutationIsRetriedAfterServerError() throws Exception {
        mockWebServer.enqueue(badGateway());
        enqueueFixture("admin-graphql/billing/app-usage-record-create.json");

        UsageRecordInput input = new UsageRecordInput();
        input.setDescription("Super Mega Plan 1000 emails");
        input.setPrice(new BigDecimal("1.00"));

        StepVerifier.create(shopifyApi.getBilling().createUsageRecord(shop, ACCESS_TOKEN, "gid://shopify/AppSubscriptionLineItem/1", input))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        JsonNode first = takeAdminGraphQLRequest();
        JsonNode second = takeAdminGraphQLRequest();
        assertThat(first.path("variables").path("idempotencyKey").asText()).isNotBlank();
        assertThat(second).isEqualTo(first);
    }

    @Test
    @DisplayName("Should send productCreate again after a 429: Shopify did not process the request")
    void testMutationIsRetriedAfterTooManyRequests() throws Exception {
        mockWebServer.enqueue(new MockResponse()
            .setResponseCode(429)
            .addHeader("Retry-After", "0.05")
            .setBody("{\"errors\":\"Exceeded 2 calls per second for api client. Reduce request rates to resume uninterrupted service.\"}"));
        enqueueFixture("admin-graphql/products/product-create.json");

        StepVerifier.create(shopifyApi.getProducts().createProduct(shop, ACCESS_TOKEN, productInput()))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        JsonNode first = takeAdminGraphQLRequest();
        assertThat(query(first)).startsWith("mutation");
        assertThat(takeAdminGraphQLRequest()).isEqualTo(first);
    }

    @Test
    @DisplayName("Should send productCreate again after a THROTTLED error: Shopify did not process the request")
    void testMutationIsRetriedAfterThrottledError() throws Exception {
        // currentlyAvailable 99 of 100 requested: the wait is 10 milliseconds
        enqueueJson(fixture("admin-graphql/errors/throttled.json").replace("\"currentlyAvailable\": 60", "\"currentlyAvailable\": 99"));
        enqueueFixture("admin-graphql/products/product-create.json");

        StepVerifier.create(shopifyApi.getProducts().createProduct(shop, ACCESS_TOKEN, productInput()))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should decide from the document: a raw mutation sent through query() is not replayed after a 502")
    void testRawMutationThroughQueryMethodIsNotReplayed() {
        mockWebServer.enqueue(badGateway());
        enqueueJson("{\"data\":{\"tagsAdd\":{\"userErrors\":[]}}}");

        String mutation = """
            # query in a comment and "mutation" in the name of the method do not decide
            mutation { tagsAdd(id: "gid://shopify/Product/1", tags: ["query"]) { userErrors { field message } } }
            """;

        StepVerifier.create(shopifyApi.getGraphQLClient().query(shop, ACCESS_TOKEN, mutation))
            .expectErrorSatisfies(error -> assertThat(httpFailure(error).getStatusCode()).isEqualTo(502))
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should not replay a Storefront mutation after a 502")
    void testStorefrontMutationIsNotReplayed() {
        mockWebServer.enqueue(badGateway());
        enqueueJson("{\"data\":{\"cartCreate\":{\"cart\":{\"id\":\"gid://shopify/Cart/1\"},\"userErrors\":[]}}}");

        StepVerifier.create(shopifyApi.getGraphQLClient().storefrontQuery(shop, "test-storefront-token",
                "mutation { cartCreate { cart { id } userErrors { field message } } }"))
            .expectError()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }
}
