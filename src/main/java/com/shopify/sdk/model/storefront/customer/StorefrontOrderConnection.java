package com.shopify.sdk.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import com.shopify.sdk.model.storefront.order.StorefrontOrder;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated storefront orders.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontOrderConnection {

    @JsonProperty("edges")
    private List<StorefrontOrderEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<StorefrontOrder> nodes;

    @JsonProperty("totalCount")
    private Integer totalCount;
}
