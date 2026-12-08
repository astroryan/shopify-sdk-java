package com.shopify.sdk.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for PriceListPrice in GraphQL pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class PriceListPriceEdge extends Edge<PriceListPrice> {

    @JsonProperty("node")
    private PriceListPrice node;

    @JsonProperty("cursor")
    private String cursor;
}
