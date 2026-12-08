package com.shopify.sdk.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated order line items.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderLineItemConnection {

    @JsonProperty("edges")
    private List<OrderLineItemEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<OrderLineItem> nodes;
}
