package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import io.github.astroryan.commerce.shopify.model.storefront.cart.StorefrontSellingPlan;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for selling plans.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanConnection {

    @JsonProperty("edges")
    private List<SellingPlanEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<StorefrontSellingPlan> nodes;
}
