package io.github.astroryan.commerce.shopify.model.market;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A connection for market regions.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketRegionConnection {

    @JsonProperty("edges")
    private List<MarketRegionEdge> edges;

    @JsonProperty("nodes")
    private List<MarketRegion> nodes;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;
}
