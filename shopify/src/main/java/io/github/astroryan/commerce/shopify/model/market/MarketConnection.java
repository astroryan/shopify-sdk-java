package io.github.astroryan.commerce.shopify.model.market;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.github.astroryan.commerce.shopify.model.common.Connection;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * An auto-generated type for paginating through multiple Markets.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class MarketConnection extends Connection<Market> {

    @JsonProperty("edges")
    private List<MarketEdge> edges;

    @JsonProperty("nodes")
    private List<Market> nodes;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<Market>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    @JsonSetter("edges")
    public void setMarketEdges(List<MarketEdge> edges) {
        this.edges = edges;
    }

    public void setNodes(List<Market> nodes) {
        this.nodes = nodes;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
