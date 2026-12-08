package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for SellingPlanGroup in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanGroupEdge {

    @JsonProperty("node")
    private StorefrontSellingPlanGroup node;

    @JsonProperty("cursor")
    private String cursor;
}
