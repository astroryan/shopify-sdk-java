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
 * Connection wrapper for paginated PriceListPrice results.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class PriceListPriceConnection extends Connection<PriceListPrice> {

    @JsonProperty("edges")
    private List<PriceListPriceEdge> priceListPriceEdges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<PriceListPrice>> getEdges() {
        return priceListPriceEdges == null ? List.of() : List.copyOf(priceListPriceEdges);
    }

    @JsonSetter("edges")
    public void setPriceListPriceEdges(List<PriceListPriceEdge> edges) {
        this.priceListPriceEdges = edges;
    }

    public List<PriceListPriceEdge> getPriceListPriceEdges() {
        return priceListPriceEdges;
    }
}
