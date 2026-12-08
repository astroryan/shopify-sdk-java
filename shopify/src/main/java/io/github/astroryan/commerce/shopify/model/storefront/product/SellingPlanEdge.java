package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.cart.StorefrontSellingPlan;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for SellingPlan in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanEdge {

    @JsonProperty("node")
    private StorefrontSellingPlan node;

    @JsonProperty("cursor")
    private String cursor;
}
