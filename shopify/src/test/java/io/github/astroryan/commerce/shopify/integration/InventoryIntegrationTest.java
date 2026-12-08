package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryLevel;
import io.github.astroryan.commerce.shopify.service.inventory.InventoryService.InventoryChange;
import io.github.astroryan.commerce.shopify.service.inventory.InventoryService.InventoryItemUpdate;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Inventory through {@code ShopifyApi.getInventory()} against the mock server:
 * inventoryAdjustQuantities, inventory levels per location, inventory items, and the REST endpoints.
 */
@DisplayName("Inventory Integration Tests")
public class InventoryIntegrationTest extends BaseIntegrationTest {

    private static final String ITEM_ID = "gid://shopify/InventoryItem/30322695";
    private static final String LOCATION_ID = "gid://shopify/Location/124656943";
    private static final String LEVEL_ID = "gid://shopify/InventoryLevel/523463154?inventory_item_id=30322695";

    @Test
    @DisplayName("Should adjust quantities with inventoryAdjustQuantities, an idempotency key and changeFromQuantity")
    void testAdjustInventoryQuantities() throws Exception {
        enqueueFixture("admin-graphql/inventory/inventory-adjust-quantities.json");

        List<InventoryChange> changes = List.of(
            InventoryChange.builder().inventoryItemId(ITEM_ID).locationId(LOCATION_ID).delta(-4).changeFromQuantity(10).build(),
            InventoryChange.builder().inventoryItemId(ITEM_ID).locationId(LOCATION_ID).delta(-4).build());

        StepVerifier.create(shopifyApi.getInventory().adjustInventoryQuantities(shop, ACCESS_TOKEN, "available", "correction", changes))
            .assertNext(levels -> {
                assertThat(levels).hasSize(2);
                InventoryLevel level = levels.get(0);
                assertThat(level.getInventoryItemId()).isEqualTo(ITEM_ID);
                assertThat(level.getLocationId()).isEqualTo(LOCATION_ID);
                assertThat(level.getAvailable()).isEqualTo(6);
                assertThat(level.getQuantities()).singleElement().satisfies(quantity -> {
                    assertThat(quantity.getName()).isEqualTo("available");
                    assertThat(quantity.getQuantity()).isEqualTo(6);
                });
                // quantityAfterChange is null for a quantity that Shopify does not report
                assertThat(levels.get(1).getQuantities()).isNull();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation inventoryAdjustQuantities($input: InventoryAdjustQuantitiesInput!, $idempotencyKey: String!)",
            "inventoryAdjustQuantities(input: $input) @idempotent(key: $idempotencyKey)",
            "quantityAfterChange");
        // The mutations that 2026-10 no longer has
        assertThat(query(body)).doesNotContain("inventoryAdjustQuantity(", "inventoryBulkAdjustQuantityAtLocation");

        JsonNode variables = body.path("variables");
        assertThatCode(() -> UUID.fromString(variables.path("idempotencyKey").asText())).doesNotThrowAnyException();
        JsonNode input = variables.path("input");
        assertThat(input.path("name").asText()).isEqualTo("available");
        assertThat(input.path("reason").asText()).isEqualTo("correction");
        assertThat(input.path("changes")).hasSize(2);
        JsonNode first = input.path("changes").get(0);
        assertThat(first.path("inventoryItemId").asText()).isEqualTo(ITEM_ID);
        assertThat(first.path("locationId").asText()).isEqualTo(LOCATION_ID);
        assertThat(first.path("delta").asInt()).isEqualTo(-4);
        assertThat(first.path("changeFromQuantity").asInt()).isEqualTo(10);
        // Shopify requires the field; an explicit null skips the compare-and-set check
        JsonNode second = input.path("changes").get(1);
        assertThat(second.has("changeFromQuantity")).isTrue();
        assertThat(second.path("changeFromQuantity").isNull()).isTrue();
        assertThat(second.has("ledgerDocumentUri")).isFalse();
    }

    @Test
    @DisplayName("Should send a new idempotency key for each adjustment")
    void testIdempotencyKeyIsUniquePerCall() throws Exception {
        enqueueFixture("admin-graphql/inventory/inventory-adjust-quantities.json");
        enqueueFixture("admin-graphql/inventory/inventory-adjust-quantities.json");
        List<InventoryChange> changes = List.of(
            InventoryChange.builder().inventoryItemId(ITEM_ID).locationId(LOCATION_ID).delta(1).build());

        shopifyApi.getInventory().adjustInventoryQuantities(shop, ACCESS_TOKEN, "available", "correction", changes).block(TIMEOUT);
        shopifyApi.getInventory().adjustInventoryQuantities(shop, ACCESS_TOKEN, "available", "correction", changes).block(TIMEOUT);

        String firstKey = takeAdminGraphQLRequest().path("variables").path("idempotencyKey").asText();
        String secondKey = takeAdminGraphQLRequest().path("variables").path("idempotencyKey").asText();
        assertThat(firstKey).isNotBlank().isNotEqualTo(secondKey);
    }

    @Test
    @DisplayName("Should report userErrors of inventoryAdjustQuantities as ShopifyApiException")
    void testAdjustInventoryQuantitiesUserErrors() {
        enqueueFixture("admin-graphql/inventory/inventory-adjust-quantities-user-errors.json");
        List<InventoryChange> changes = List.of(
            InventoryChange.builder().inventoryItemId(ITEM_ID).locationId(LOCATION_ID).delta(1).changeFromQuantity(3).build());

        StepVerifier.create(shopifyApi.getInventory().adjustInventoryQuantities(shop, ACCESS_TOKEN, "available", "correction", changes))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("CHANGE_FROM_QUANTITY_STALE")
                .hasMessageContaining("does not match the persisted quantity"))
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Deprecated adjustInventoryQuantity should read the inventory level, then adjust")
    @SuppressWarnings("deprecation")
    void testDeprecatedAdjustInventoryQuantity() throws Exception {
        enqueueFixture("admin-graphql/inventory/inventory-level.json");
        enqueueFixture("admin-graphql/inventory/inventory-adjust-quantities.json");

        StepVerifier.create(shopifyApi.getInventory().adjustInventoryQuantity(shop, ACCESS_TOKEN, LEVEL_ID, "available", -4))
            .assertNext(level -> {
                assertThat(level.getId()).isEqualTo(LEVEL_ID);
                assertThat(level.getInventoryItemId()).isEqualTo(ITEM_ID);
                assertThat(level.getAvailable()).isEqualTo(6);
            })
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        JsonNode lookup = takeAdminGraphQLRequest();
        assertThat(query(lookup)).contains("inventoryLevel(id: $id)", "item { id }", "location { id }");
        assertThat(lookup.path("variables").path("id").asText()).isEqualTo(LEVEL_ID);

        JsonNode adjust = takeAdminGraphQLRequest();
        assertThat(query(adjust)).contains("inventoryAdjustQuantities(input: $input) @idempotent(key: $idempotencyKey)");
        JsonNode input = adjust.path("variables").path("input");
        assertThat(input.path("reason").asText()).isEqualTo("correction");
        assertThat(input.path("changes").get(0).path("inventoryItemId").asText()).isEqualTo(ITEM_ID);
        assertThat(input.path("changes").get(0).path("locationId").asText()).isEqualTo(LOCATION_ID);
        assertThat(input.path("changes").get(0).path("delta").asInt()).isEqualTo(-4);
    }

    @Test
    @DisplayName("Should read inventory levels of a location with named quantities and a cursor")
    void testGetInventoryLevelsAtLocation() throws Exception {
        enqueueFixture("admin-graphql/inventory/location-inventory-levels.json");

        StepVerifier.create(shopifyApi.getInventory()
                .getInventoryLevelsAtLocation(shop, ACCESS_TOKEN, LOCATION_ID, 2, "eyJsYXN0X2lkIjo1MjM0NjMxNTN9"))
            .assertNext(levels -> {
                assertThat(levels).hasSize(2);
                InventoryLevel level = levels.get(0);
                assertThat(level.getId()).isEqualTo(LEVEL_ID);
                assertThat(level.getInventoryItemId()).isEqualTo(ITEM_ID);
                assertThat(level.getLocationId()).isEqualTo(LOCATION_ID);
                // The GraphQL type has named quantities; "available" also fills the REST-named field
                assertThat(level.getQuantities()).extracting("name").containsExactly("available", "committed", "incoming", "on_hand");
                assertThat(level.getQuantities()).extracting("quantity").containsExactly(10, 2, 0, 12);
                assertThat(level.getAvailable()).isEqualTo(10);
                assertThat(level.getUpdatedAt()).hasToString("2026-11-30T14:20:00Z");
                assertThat(levels.get(1).getAvailable()).isZero();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        // QueryRoot.inventoryLevels no longer exists: the levels are read through the location
        assertThat(query(body)).contains("location(id: $locationId) { inventoryLevels(first: $first, after: $after)",
            "quantities(names: [\"available\", \"committed\", \"incoming\", \"on_hand\"]) { name quantity }");
        assertThat(body.path("variables").path("locationId").asText()).isEqualTo(LOCATION_ID);
        assertThat(body.path("variables").path("first").asInt()).isEqualTo(2);
        assertThat(body.path("variables").path("after").asText()).isEqualTo("eyJsYXN0X2lkIjo1MjM0NjMxNTN9");
    }

    @Test
    @DisplayName("Should read an inventory item with unitCost and harmonized system codes as a connection")
    void testGetInventoryItem() throws Exception {
        enqueueFixture("admin-graphql/inventory/inventory-item.json");

        StepVerifier.create(shopifyApi.getInventory().getInventoryItem(shop, ACCESS_TOKEN, ITEM_ID))
            .assertNext(item -> {
                assertThat(item.getId()).isEqualTo(ITEM_ID);
                assertThat(item.getSku()).isEqualTo("element-151");
                assertThat(item.getTracked()).isTrue();
                // GraphQL names are read into the REST-shaped DTO
                assertThat(item.getRequiresShipping()).isTrue();
                assertThat(item.getCountryCodeOfOrigin()).isEqualTo("CA");
                assertThat(item.getHarmonizedSystemCode()).isEqualTo("950611");
                assertThat(item.getCreatedAt()).hasToString("2026-08-01T10:00:00Z");
                assertThat(item.getDuplicateSkuCount()).isZero();
                assertThat(item.getUnitCost().getAmount()).isEqualTo("210.00");
                assertThat(item.getUnitCost().getCurrencyCode()).isEqualTo("USD");
                assertThat(item.getCountryHarmonizedSystemCodes()).hasSize(2);
                assertThat(item.getCountryHarmonizedSystemCodes()[0].getCountryCode()).isEqualTo("US");
                assertThat(item.getCountryHarmonizedSystemCodes()[0].getHarmonizedSystemCode()).isEqualTo("9506110000");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("unitCost { amount currencyCode }",
            "countryHarmonizedSystemCodes(first: 50) { nodes { countryCode harmonizedSystemCode } }");
        assertThat(query(body)).doesNotContain("inventoryLevels");
    }

    @Test
    @DisplayName("Should adjust a REST inventory level with available_adjustment at the configured version")
    void testRestAdjustInventoryLevel() throws Exception {
        enqueueFixture("rest/inventory-level.json");

        StepVerifier.create(shopifyApi.getInventory().adjustInventoryLevel(shop, ACCESS_TOKEN, "808950810", "655441491", 5))
            .assertNext(level -> {
                assertThat(level.getInventoryItemId()).isEqualTo("808950810");
                assertThat(level.getLocationId()).isEqualTo("655441491");
                assertThat(level.getAvailable()).isEqualTo(6);
                assertThat(level.getAdminGraphqlApiId()).startsWith("gid://shopify/InventoryLevel/");
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        // One version prefix; the services used to add a second, hard-coded one
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/inventory_levels/adjust.json");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo(ACCESS_TOKEN);
        JsonNode body = json(request);
        assertThat(body.path("available_adjustment").asInt()).isEqualTo(5);
        assertThat(body.has("quantity_adjustment")).isFalse();
        assertThat(body.path("inventory_item_id").asText()).isEqualTo("808950810");
        assertThat(body.path("location_id").asText()).isEqualTo("655441491");
    }

    @Test
    @DisplayName("Should update a REST inventory item with PUT and snake_case fields")
    void testRestUpdateInventoryItem() throws Exception {
        enqueueFixture("rest/inventory-item.json");

        InventoryItemUpdate update = InventoryItemUpdate.builder().sku("new sku").countryCodeOfOrigin("FR").requiresShipping(true).build();

        StepVerifier.create(shopifyApi.getInventory().updateInventoryItem(shop, ACCESS_TOKEN, "808950810", update))
            .assertNext(item -> {
                assertThat(item.getId()).isEqualTo("808950810");
                assertThat(item.getSku()).isEqualTo("new sku");
                assertThat(item.getCost()).isEqualByComparingTo(new BigDecimal("25.00"));
                assertThat(item.getCountryCodeOfOrigin()).isEqualTo("FR");
                assertThat(item.getRequiresShipping()).isTrue();
                assertThat(item.getCountryHarmonizedSystemCodes()[0].getCountryCode()).isEqualTo("CA");
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("PUT");
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/inventory_items/808950810.json");
        JsonNode item = json(request).path("inventory_item");
        assertThat(item.path("sku").asText()).isEqualTo("new sku");
        assertThat(item.path("country_code_of_origin").asText()).isEqualTo("FR");
        assertThat(item.path("requires_shipping").asBoolean()).isTrue();
        assertThat(item.has("countryCodeOfOrigin")).isFalse();
    }
}
