package com.shopify.sdk.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import com.shopify.sdk.model.storefront.cart.SellingPlanAllocation;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for selling plan allocations.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanAllocationConnection {

    @JsonProperty("edges")
    private List<SellingPlanAllocationEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<SellingPlanAllocation> nodes;
}
