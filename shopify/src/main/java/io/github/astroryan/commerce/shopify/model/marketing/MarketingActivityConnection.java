package com.shopify.sdk.model.marketing;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.shopify.sdk.model.common.Connection;
import com.shopify.sdk.model.common.Edge;
import com.shopify.sdk.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated marketing activities.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class MarketingActivityConnection extends Connection<MarketingActivity> {

    @JsonProperty("edges")
    private List<MarketingActivityEdge> marketingActivityEdges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<MarketingActivity>> getEdges() {
        return marketingActivityEdges == null ? List.of() : List.copyOf(marketingActivityEdges);
    }

    @JsonSetter("edges")
    public void setMarketingActivityEdges(List<MarketingActivityEdge> edges) {
        this.marketingActivityEdges = edges;
    }
}
