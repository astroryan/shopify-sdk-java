package com.shopify.sdk.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated cart lines.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartLineConnection {

    @JsonProperty("edges")
    private List<CartLineEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<CartLine> nodes;
}
