package com.shopify.sdk.model.payment;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.shopify.sdk.model.common.Connection;
import com.shopify.sdk.model.common.Edge;
import com.shopify.sdk.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A connection for payment disputes.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class PaymentDisputeConnection extends Connection<PaymentDispute> {

    @JsonProperty("edges")
    private List<PaymentDisputeEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<PaymentDispute>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<PaymentDisputeEdge> getPaymentDisputeEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setPaymentDisputeEdges(List<PaymentDisputeEdge> edges) {
        this.edges = edges;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
