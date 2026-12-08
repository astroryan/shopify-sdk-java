package io.github.astroryan.commerce.shopify.service.inventory;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.ShopifyRestClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.config.JacksonConfiguration;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryItem;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryLevel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    private static final String SHOP = "test-shop.myshopify.com";
    private static final String TOKEN = "test-token";

    @Mock
    private ShopifyGraphQLClient graphQLClient;

    @Mock
    private ShopifyRestClient restClient;

    private ObjectMapper objectMapper;
    private InventoryService inventoryService;

    @BeforeEach
    void setUp() {
        objectMapper = new JacksonConfiguration().objectMapper();
        inventoryService = new InventoryService(graphQLClient, restClient, objectMapper);
    }

    private GraphQLResponse response(String json) throws Exception {
        GraphQLResponse response = new GraphQLResponse();
        response.setData(objectMapper.readTree(json));
        return response;
    }

    @Test
    @DisplayName("Should adjust quantities with inventoryAdjustQuantities and an idempotency key")
    void testAdjustInventoryQuantities() throws Exception {
        // Given
        ArgumentCaptor<String> document = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, Object>> variables = ArgumentCaptor.forClass(Map.class);
        when(graphQLClient.query(eq(SHOP), eq(TOKEN), document.capture(), variables.capture()))
            .thenReturn(Mono.just(response("""
                {"inventoryAdjustQuantities":{"inventoryAdjustmentGroup":{"id":"gid://shopify/InventoryAdjustmentGroup/1",
                  "reason":"correction","changes":[{"name":"available","delta":-4,"quantityAfterChange":6,
                  "item":{"id":"gid://shopify/InventoryItem/30"},"location":{"id":"gid://shopify/Location/12"}}]},
                  "userErrors":[]}}
                """)));
        InventoryService.InventoryChange change = InventoryService.InventoryChange.builder()
            .inventoryItemId("gid://shopify/InventoryItem/30")
            .locationId("gid://shopify/Location/12")
            .delta(-4)
            .build();

        // When
        Mono<List<InventoryLevel>> result =
            inventoryService.adjustInventoryQuantities(SHOP, TOKEN, "available", "correction", List.of(change));

        // Then
        StepVerifier.create(result)
            .assertNext(levels -> {
                assertThat(levels).hasSize(1);
                assertThat(levels.get(0).getInventoryItemId()).isEqualTo("gid://shopify/InventoryItem/30");
                assertThat(levels.get(0).getLocationId()).isEqualTo("gid://shopify/Location/12");
                assertThat(levels.get(0).getAvailable()).isEqualTo(6);
            })
            .verifyComplete();

        assertThat(document.getValue()).contains("inventoryAdjustQuantities(input: $input) @idempotent(key: $idempotencyKey)");
        assertThat(variables.getValue().get("idempotencyKey")).asString().isNotBlank();
        Map<?, ?> input = (Map<?, ?>) variables.getValue().get("input");
        assertThat(input.get("name")).isEqualTo("available");
        assertThat(input.get("reason")).isEqualTo("correction");
        Map<?, ?> sentChange = (Map<?, ?>) ((List<?>) input.get("changes")).get(0);
        assertThat(sentChange.get("delta")).isEqualTo(-4);
        // Shopify requires the field even when the compare quantity is skipped
        assertThat(sentChange.containsKey("changeFromQuantity")).isTrue();
        assertThat(sentChange.get("changeFromQuantity")).isNull();
    }

    @Test
    @DisplayName("Should report user errors of an inventory adjustment")
    void testAdjustInventoryQuantitiesUserError() throws Exception {
        // Given
        when(graphQLClient.query(eq(SHOP), eq(TOKEN), anyString(), anyMap()))
            .thenReturn(Mono.just(response("""
                {"inventoryAdjustQuantities":{"inventoryAdjustmentGroup":null,
                  "userErrors":[{"field":["input","changes","0"],"message":"stale","code":"CHANGE_FROM_QUANTITY_STALE"}]}}
                """)));
        InventoryService.InventoryChange change = InventoryService.InventoryChange.builder()
            .inventoryItemId("gid://shopify/InventoryItem/30")
            .locationId("gid://shopify/Location/12")
            .delta(1)
            .changeFromQuantity(3)
            .build();

        // When / Then
        StepVerifier.create(inventoryService.adjustInventoryQuantities(SHOP, TOKEN, "available", "correction", List.of(change)))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("CHANGE_FROM_QUANTITY_STALE"))
            .verify();
    }

    @Test
    @DisplayName("Should read the inventory levels of a location")
    void testGetInventoryLevelsAtLocation() throws Exception {
        // Given
        ArgumentCaptor<Map<String, Object>> variables = ArgumentCaptor.forClass(Map.class);
        when(graphQLClient.query(eq(SHOP), eq(TOKEN), anyString(), variables.capture()))
            .thenReturn(Mono.just(response("""
                {"location":{"inventoryLevels":{"edges":[{"cursor":"c1","node":{"id":"gid://shopify/InventoryLevel/1?inventory_item_id=30",
                  "quantities":[{"name":"available","quantity":7},{"name":"on_hand","quantity":9}],
                  "item":{"id":"gid://shopify/InventoryItem/30"},"updatedAt":"2026-11-01T10:00:00Z"}}],
                  "pageInfo":{"hasNextPage":false,"hasPreviousPage":false}}}}
                """)));

        // When
        Mono<List<InventoryLevel>> result =
            inventoryService.getInventoryLevelsAtLocation(SHOP, TOKEN, "gid://shopify/Location/12", null, null);

        // Then
        StepVerifier.create(result)
            .assertNext(levels -> {
                assertThat(levels).hasSize(1);
                assertThat(levels.get(0).getInventoryItemId()).isEqualTo("gid://shopify/InventoryItem/30");
                assertThat(levels.get(0).getLocationId()).isEqualTo("gid://shopify/Location/12");
                assertThat(levels.get(0).getAvailable()).isEqualTo(7);
                assertThat(levels.get(0).getQuantities()).hasSize(2);
            })
            .verifyComplete();
        assertThat(variables.getValue()).containsEntry("locationId", "gid://shopify/Location/12").doesNotContainKey("after");
    }

    @Test
    @DisplayName("Should read harmonized system codes from the connection")
    void testGetInventoryItem() throws Exception {
        // Given
        ObjectNode data = (ObjectNode) objectMapper.readTree("""
            {"inventoryItem":{"id":"gid://shopify/InventoryItem/30","sku":"SKU-1","tracked":true,"requiresShipping":true,
              "unitCost":{"amount":"4.50","currencyCode":"USD"},
              "countryHarmonizedSystemCodes":{"nodes":[{"countryCode":"CA","harmonizedSystemCode":"620462"}]},
              "duplicateSkuCount":0}}
            """);
        GraphQLResponse response = new GraphQLResponse();
        response.setData(data);
        when(graphQLClient.query(eq(SHOP), eq(TOKEN), anyString(), anyMap())).thenReturn(Mono.just(response));

        // When
        Mono<InventoryItem> result = inventoryService.getInventoryItem(SHOP, TOKEN, "gid://shopify/InventoryItem/30");

        // Then
        StepVerifier.create(result)
            .assertNext(item -> {
                assertThat(item.getSku()).isEqualTo("SKU-1");
                assertThat(item.getCountryHarmonizedSystemCodes()).hasSize(1);
                assertThat(item.getCountryHarmonizedSystemCodes()[0].getHarmonizedSystemCode()).isEqualTo("620462");
            })
            .verifyComplete();
    }
}
