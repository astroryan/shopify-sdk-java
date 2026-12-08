package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.cart.SellingPlanAllocation;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for SellingPlanAllocation in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanAllocationEdge {

    @JsonProperty("node")
    private SellingPlanAllocation node;

    @JsonProperty("cursor")
    private String cursor;
}
