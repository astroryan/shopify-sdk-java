package io.github.astroryan.commerce.shopify.model.inventory;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.AllArgsConstructor;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InventoryLevel {
    
    @JsonProperty("inventory_item_id")
    private String inventoryItemId;
    
    @JsonProperty("location_id")
    private String locationId;
    
    @JsonProperty("available")
    private Integer available;
    
    @JsonProperty("updated_at")
    @JsonAlias("updatedAt")
    private Instant updatedAt;
    
    @JsonProperty("admin_graphql_api_id")
    private String adminGraphqlApiId;
    
    // GraphQL-only fields: the GraphQL InventoryLevel has no `available`, it reports named quantities
    @JsonProperty("id")
    private String id;
    
    @JsonProperty("quantities")
    private List<InventoryQuantity> quantities;
    
    public boolean hasStock() {
        return available != null && available > 0;
    }
    
    public boolean isOutOfStock() {
        return available == null || available <= 0;
    }
    
    public boolean isLowStock(int threshold) {
        return available != null && available > 0 && available <= threshold;
    }
}