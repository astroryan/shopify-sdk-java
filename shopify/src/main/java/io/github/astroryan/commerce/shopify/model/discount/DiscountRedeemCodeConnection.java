package io.github.astroryan.commerce.shopify.model.discount;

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
 * A connection for discount redeem codes.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class DiscountRedeemCodeConnection extends Connection<DiscountRedeemCode> {

    @JsonProperty("edges")
    private List<DiscountRedeemCodeEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<DiscountRedeemCode>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<DiscountRedeemCodeEdge> getDiscountRedeemCodeEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setDiscountRedeemCodeEdges(List<DiscountRedeemCodeEdge> edges) {
        this.edges = edges;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
