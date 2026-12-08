package com.shopify.sdk.model.market;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * An edge in a market region connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketRegionEdge {

    @JsonProperty("node")
    private MarketRegion node;

    @JsonProperty("cursor")
    private String cursor;
}
