package io.github.astroryan.commerce.shopify.model.customer;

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
 * An auto-generated type for paginating through customer payment methods.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CustomerPaymentMethodConnection extends Connection<CustomerPaymentMethod> {

    /**
     * A list of edges.
     */
    @JsonProperty("edges")
    private List<CustomerPaymentMethodEdge> edges;

    /**
     * A list of the nodes contained in the edges.
     */
    @JsonProperty("nodes")
    private List<CustomerPaymentMethod> nodes;

    /**
     * Information to aid in pagination.
     */
    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<CustomerPaymentMethod>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<CustomerPaymentMethodEdge> getPaymentMethodEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setPaymentMethodEdges(List<CustomerPaymentMethodEdge> edges) {
        this.edges = edges;
    }

    public void setNodes(List<CustomerPaymentMethod> nodes) {
        this.nodes = nodes;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
