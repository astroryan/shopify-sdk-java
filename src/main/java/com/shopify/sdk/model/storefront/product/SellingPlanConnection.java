package com.shopify.sdk.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import com.shopify.sdk.model.storefront.cart.StorefrontSellingPlan;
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
