package io.github.astroryan.commerce.shopify.model.refund;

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
 * A connection for refund line items.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class RefundLineItemConnection extends Connection<RefundLineItem> {

    @JsonProperty("edges")
    private List<RefundLineItemEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<RefundLineItem>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<RefundLineItemEdge> getRefundLineItemEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setRefundLineItemEdges(List<RefundLineItemEdge> edges) {
        this.edges = edges;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
