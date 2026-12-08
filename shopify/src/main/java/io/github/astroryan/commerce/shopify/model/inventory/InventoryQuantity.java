package io.github.astroryan.commerce.shopify.model.inventory;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.Instant;

/**
 * A named quantity of an inventory level (GraphQL InventoryLevel.quantities),
 * for example "available", "on_hand", "committed" or "incoming".
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryQuantity {

    @JsonProperty("id")
    private String id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("quantity")
    private Integer quantity;

    @JsonProperty("updatedAt")
    private Instant updatedAt;
}
