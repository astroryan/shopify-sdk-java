package com.shopify.sdk.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for selling plan groups.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanGroupConnection {

    @JsonProperty("edges")
    private List<SellingPlanGroupEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<StorefrontSellingPlanGroup> nodes;
}
