package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.github.astroryan.commerce.shopify.model.common.Connection;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection wrapper for paginated PriceList results.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class PriceListConnection extends Connection<PriceList> {

    @JsonProperty("edges")
    private List<PriceListEdge> priceListEdges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<PriceList>> getEdges() {
        return priceListEdges == null ? List.of() : List.copyOf(priceListEdges);
    }

    @JsonSetter("edges")
    public void setPriceListEdges(List<PriceListEdge> edges) {
        this.priceListEdges = edges;
    }

    public List<PriceListEdge> getPriceListEdges() {
        return priceListEdges;
    }
}
