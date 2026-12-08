package io.github.astroryan.commerce.shopify.service.inventory;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.ShopifyRestClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryItem;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryLevel;
import io.github.astroryan.commerce.shopify.model.inventory.InventoryQuantity;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class InventoryService {

    private final ShopifyGraphQLClient graphQLClient;
    private final ShopifyRestClient restClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String INVENTORY_LEVELS_QUERY = """
        query getInventoryLevels($locationId: ID!, $first: Int, $after: String) {
            location(id: $locationId) {
                inventoryLevels(first: $first, after: $after) {
                    edges {
                        cursor
                        node {
                            id
                            quantities(names: ["available", "committed", "incoming", "on_hand"]) {
                                name
                                quantity
                            }
                            item {
                                id
                            }
                            updatedAt
                        }
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
        }
        """;

    private static final String INVENTORY_LEVEL_QUERY = """
        query getInventoryLevel($id: ID!) {
            inventoryLevel(id: $id) {
                id
                item {
                    id
                }
                location {
                    id
                }
            }
        }
        """;

    private static final String INVENTORY_ITEM_QUERY = """
        query getInventoryItem($id: ID!) {
            inventoryItem(id: $id) {
                id
                sku
                tracked
                requiresShipping
                countryCodeOfOrigin
                provinceCodeOfOrigin
                harmonizedSystemCode
                createdAt
                updatedAt
                unitCost {
                    amount
                    currencyCode
                }
                countryHarmonizedSystemCodes(first: 50) {
                    nodes {
                        countryCode
                        harmonizedSystemCode
                    }
                }
                duplicateSkuCount
            }
        }
        """;

    // The @idempotent directive is required for inventory mutations from API version 2026-04
    private static final String INVENTORY_ADJUST_MUTATION = """
        mutation inventoryAdjustQuantities($input: InventoryAdjustQuantitiesInput!, $idempotencyKey: String!) {
            inventoryAdjustQuantities(input: $input) @idempotent(key: $idempotencyKey) {
                inventoryAdjustmentGroup {
                    id
                    reason
                    changes {
                        name
                        delta
                        quantityAfterChange
                        item {
                            id
                        }
                        location {
                            id
                        }
                    }
                }
                userErrors {
                    field
                    message
                    code
                }
            }
        }
        """;

    /**
     * Retrieves the inventory levels at one location.
     */
    public Mono<List<InventoryLevel>> getInventoryLevelsAtLocation(String shop, String accessToken,
                                                                  String locationId,
                                                                  Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("locationId", locationId);
        variables.put("first", first != null ? first : 50);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, INVENTORY_LEVELS_QUERY, variables)
            .map(response -> {
                try {
                    List<InventoryLevel> levels = new ArrayList<>();
                    var edges = response.getData().path("location").path("inventoryLevels").path("edges");
                    for (JsonNode edge : edges) {
                        levels.add(toInventoryLevel(edge.get("node"), locationId));
                    }
                    return levels;
                } catch (Exception e) {
                    log.error("Failed to parse inventory levels response", e);
                    throw new RuntimeException("Failed to parse inventory levels response", e);
                }
            });
    }

    /**
     * @deprecated The root {@code inventoryLevels} query no longer exists; inventory levels are read per location.
     *             Use {@link #getInventoryLevelsAtLocation(String, String, String, Integer, String)}.
     *             This method reads each location in turn and accepts {@code after} only for a single location.
     */
    @Deprecated
    public Mono<List<InventoryLevel>> getInventoryLevels(String shop, String accessToken,
                                                        List<String> locationIds,
                                                        Integer first, String after) {
        if (locationIds == null || locationIds.isEmpty()) {
            return Mono.error(new IllegalArgumentException("At least one location ID is required"));
        }
        if (after != null && locationIds.size() > 1) {
            return Mono.error(new IllegalArgumentException("A cursor can only be used with a single location ID"));
        }

        return Flux.fromIterable(locationIds)
            .concatMap(locationId -> getInventoryLevelsAtLocation(shop, accessToken, locationId, first, after))
            .collectList()
            .map(lists -> lists.stream().flatMap(List::stream).toList());
    }

    public Mono<InventoryItem> getInventoryItem(String shop, String accessToken, String inventoryItemId) {
        Map<String, Object> variables = Map.of("id", inventoryItemId);

        return graphQLClient.query(shop, accessToken, INVENTORY_ITEM_QUERY, variables)
            .map(response -> {
                try {
                    var data = response.getData().get("inventoryItem");
                    if (data instanceof ObjectNode item && item.has("countryHarmonizedSystemCodes")) {
                        // The DTO holds the codes as an array under its REST name
                        ObjectNode copy = item.deepCopy();
                        copy.set("country_harmonized_system_codes", copy.remove("countryHarmonizedSystemCodes").path("nodes"));
                        data = copy;
                    }
                    return objectMapper.convertValue(data, InventoryItem.class);
                } catch (Exception e) {
                    log.error("Failed to parse inventory item response", e);
                    throw new RuntimeException("Failed to parse inventory item response", e);
                }
            });
    }

    /**
     * Adjusts inventory quantities by a delta with the {@code inventoryAdjustQuantities} mutation.
     *
     * @param quantityName the quantity name to adjust, for example {@code available}
     * @param reason the reason for the adjustment, for example {@code correction}
     * @param changes the changes to apply
     * @return the inventory levels after the change, one per change, holding the adjusted quantity only
     */
    public Mono<List<InventoryLevel>> adjustInventoryQuantities(String shop, String accessToken,
                                                               String quantityName, String reason,
                                                               List<InventoryChange> changes) {
        List<Map<String, Object>> changeInputs = new ArrayList<>();
        for (InventoryChange change : changes) {
            Map<String, Object> changeInput = new HashMap<>();
            changeInput.put("inventoryItemId", change.getInventoryItemId());
            changeInput.put("locationId", change.getLocationId());
            changeInput.put("delta", change.getDelta());
            // Must always be sent; null skips the compare-and-set check
            changeInput.put("changeFromQuantity", change.getChangeFromQuantity());
            if (change.getLedgerDocumentUri() != null) {
                changeInput.put("ledgerDocumentUri", change.getLedgerDocumentUri());
            }
            changeInputs.add(changeInput);
        }

        Map<String, Object> input = Map.of(
            "name", quantityName,
            "reason", reason,
            "changes", changeInputs
        );

        Map<String, Object> variables = Map.of(
            "input", input,
            "idempotencyKey", UUID.randomUUID().toString()
        );

        return graphQLClient.query(shop, accessToken, INVENTORY_ADJUST_MUTATION, variables)
            .map(response -> {
                JsonNode payload = response.getData().path("inventoryAdjustQuantities");
                JsonNode userErrors = payload.path("userErrors");
                if (userErrors.isArray() && userErrors.size() > 0) {
                    throw new ShopifyApiException("Inventory adjustment failed: " + userErrors);
                }
                try {
                    List<InventoryLevel> levels = new ArrayList<>();
                    for (JsonNode change : payload.path("inventoryAdjustmentGroup").path("changes")) {
                        InventoryLevel level = new InventoryLevel();
                        level.setInventoryItemId(change.path("item").path("id").asText(null));
                        level.setLocationId(change.path("location").path("id").asText(null));
                        if (change.hasNonNull("quantityAfterChange")) {
                            InventoryQuantity quantity = new InventoryQuantity();
                            quantity.setName(change.path("name").asText(null));
                            quantity.setQuantity(change.get("quantityAfterChange").asInt());
                            level.setQuantities(List.of(quantity));
                            if ("available".equals(quantity.getName())) {
                                level.setAvailable(quantity.getQuantity());
                            }
                        }
                        levels.add(level);
                    }
                    return levels;
                } catch (Exception e) {
                    log.error("Failed to parse inventory adjust response", e);
                    throw new RuntimeException("Failed to parse inventory adjust response", e);
                }
            });
    }

    /**
     * @deprecated {@code inventoryAdjustQuantity} no longer exists. Use
     *             {@link #adjustInventoryQuantities(String, String, String, String, List)}, which takes the
     *             inventory item and location. This method first reads them from the inventory level,
     *             and adjusts with reason {@code correction} and without a compare quantity.
     */
    @Deprecated
    public Mono<InventoryLevel> adjustInventoryQuantity(String shop, String accessToken,
                                                       String inventoryLevelId,
                                                       String quantityName,
                                                       int quantityDelta) {
        Map<String, Object> variables = Map.of("id", inventoryLevelId);

        return graphQLClient.query(shop, accessToken, INVENTORY_LEVEL_QUERY, variables)
            .flatMap(response -> {
                JsonNode level = response.getData().path("inventoryLevel");
                if (!level.hasNonNull("id")) {
                    return Mono.error(new ShopifyApiException("Inventory level not found: " + inventoryLevelId));
                }
                InventoryChange change = InventoryChange.builder()
                    .inventoryItemId(level.path("item").path("id").asText())
                    .locationId(level.path("location").path("id").asText())
                    .delta(quantityDelta)
                    .build();
                return adjustInventoryQuantities(shop, accessToken, quantityName, "correction", List.of(change));
            })
            .map(levels -> {
                InventoryLevel level = levels.isEmpty() ? new InventoryLevel() : levels.get(0);
                level.setId(inventoryLevelId);
                return level;
            });
    }

    /**
     * @deprecated {@code inventoryBulkAdjustQuantityAtLocation} no longer exists. Use
     *             {@link #adjustInventoryQuantities(String, String, String, String, List)}.
     *             This method adjusts with reason {@code correction} and without a compare quantity;
     *             all adjustments must have the same quantity name ({@code available} when not set).
     */
    @Deprecated
    public Mono<List<InventoryLevel>> bulkAdjustInventory(String shop, String accessToken,
                                                         String locationId,
                                                         List<InventoryAdjustment> adjustments) {
        String quantityName = null;
        List<InventoryChange> changes = new ArrayList<>();
        for (InventoryAdjustment adjustment : adjustments) {
            String name = adjustment.getQuantityName() != null ? adjustment.getQuantityName() : "available";
            if (quantityName != null && !quantityName.equals(name)) {
                return Mono.error(new IllegalArgumentException("All adjustments must have the same quantity name"));
            }
            quantityName = name;
            changes.add(InventoryChange.builder()
                .inventoryItemId(adjustment.getInventoryItemId())
                .locationId(locationId)
                .delta(adjustment.getQuantityDelta())
                .build());
        }
        if (changes.isEmpty()) {
            return Mono.just(List.of());
        }

        return adjustInventoryQuantities(shop, accessToken, quantityName, "correction", changes);
    }

    public Mono<List<InventoryItem>> getInventoryItems(String shop, String accessToken, List<String> ids) {
        String endpoint = "/inventory_items.json";
        Map<String, Object> params = Map.of("ids", String.join(",", ids));

        return restClient.get(shop, accessToken, endpoint, params)
            .map(response -> {
                try {
                    var data = response.get("inventory_items");
                    return objectMapper.convertValue(data,
                        objectMapper.getTypeFactory().constructCollectionType(List.class, InventoryItem.class));
                } catch (Exception e) {
                    log.error("Failed to parse inventory items response", e);
                    throw new RuntimeException("Failed to parse inventory items response", e);
                }
            });
    }

    public Mono<InventoryItem> updateInventoryItem(String shop, String accessToken, String inventoryItemId, InventoryItemUpdate update) {
        String endpoint = "/inventory_items/" + inventoryItemId + ".json";

        return restClient.put(shop, accessToken, endpoint, Map.of("inventory_item", update))
            .map(response -> {
                try {
                    var data = response.get("inventory_item");
                    return objectMapper.convertValue(data, InventoryItem.class);
                } catch (Exception e) {
                    log.error("Failed to parse update inventory item response", e);
                    throw new RuntimeException("Failed to parse update inventory item response", e);
                }
            });
    }

    public Mono<List<InventoryLevel>> getInventoryLevelsRestAPI(String shop, String accessToken,
                                                               List<String> inventoryItemIds,
                                                               List<String> locationIds) {
        String endpoint = "/inventory_levels.json";
        Map<String, Object> params = new HashMap<>();
        if (inventoryItemIds != null && !inventoryItemIds.isEmpty()) {
            params.put("inventory_item_ids", String.join(",", inventoryItemIds));
        }
        if (locationIds != null && !locationIds.isEmpty()) {
            params.put("location_ids", String.join(",", locationIds));
        }

        return restClient.get(shop, accessToken, endpoint, params)
            .map(response -> {
                try {
                    var data = response.get("inventory_levels");
                    return objectMapper.convertValue(data,
                        objectMapper.getTypeFactory().constructCollectionType(List.class, InventoryLevel.class));
                } catch (Exception e) {
                    log.error("Failed to parse inventory levels REST response", e);
                    throw new RuntimeException("Failed to parse inventory levels REST response", e);
                }
            });
    }

    public Mono<InventoryLevel> setInventoryLevel(String shop, String accessToken,
                                                 String inventoryItemId, String locationId, Integer available) {
        String endpoint = "/inventory_levels/set.json";
        Map<String, Object> body = Map.of(
            "inventory_item_id", inventoryItemId,
            "location_id", locationId,
            "available", available
        );

        return restClient.post(shop, accessToken, endpoint, body)
            .map(response -> {
                try {
                    var data = response.get("inventory_level");
                    return objectMapper.convertValue(data, InventoryLevel.class);
                } catch (Exception e) {
                    log.error("Failed to parse set inventory level response", e);
                    throw new RuntimeException("Failed to parse set inventory level response", e);
                }
            });
    }

    public Mono<InventoryLevel> adjustInventoryLevel(String shop, String accessToken,
                                                    String inventoryItemId, String locationId, Integer quantityAdjustment) {
        String endpoint = "/inventory_levels/adjust.json";
        Map<String, Object> body = Map.of(
            "inventory_item_id", inventoryItemId,
            "location_id", locationId,
            "available_adjustment", quantityAdjustment
        );

        return restClient.post(shop, accessToken, endpoint, body)
            .map(response -> {
                try {
                    var data = response.get("inventory_level");
                    return objectMapper.convertValue(data, InventoryLevel.class);
                } catch (Exception e) {
                    log.error("Failed to parse adjust inventory level response", e);
                    throw new RuntimeException("Failed to parse adjust inventory level response", e);
                }
            });
    }

    // Maps a GraphQL InventoryLevel node to the DTO, which holds the item and location as IDs
    private InventoryLevel toInventoryLevel(JsonNode node, String locationId) {
        ObjectNode copy = node.deepCopy();
        JsonNode item = copy.remove("item");

        InventoryLevel level = objectMapper.convertValue(copy, InventoryLevel.class);
        if (item != null) {
            level.setInventoryItemId(item.path("id").asText(null));
        }
        level.setLocationId(locationId);
        if (level.getQuantities() != null) {
            level.getQuantities().stream()
                .filter(quantity -> "available".equals(quantity.getName()))
                .findFirst()
                .ifPresent(quantity -> level.setAvailable(quantity.getQuantity()));
        }
        return level;
    }

    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    public static class InventoryAdjustment {
        private String inventoryItemId;
        private String quantityName;
        private Integer quantityDelta;
    }

    /**
     * One change of the {@code inventoryAdjustQuantities} mutation.
     */
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    public static class InventoryChange {
        private String inventoryItemId;
        private String locationId;
        private Integer delta;
        /** The quantity expected before the change; null skips the check. */
        private Integer changeFromQuantity;
        /** Required by Shopify for every quantity name except {@code available}. */
        private String ledgerDocumentUri;
    }

    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    @JsonNaming(PropertyNamingStrategies.SnakeCaseStrategy.class)
    public static class InventoryItemUpdate {
        private String sku;
        private Boolean tracked;
        private String countryCodeOfOrigin;
        private String provinceCodeOfOrigin;
        private String harmonizedSystemCode;
        private Boolean requiresShipping;
    }
}
