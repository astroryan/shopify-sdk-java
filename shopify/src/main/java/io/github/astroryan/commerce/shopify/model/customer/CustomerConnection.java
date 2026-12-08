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
 * An auto-generated type for paginating through multiple Customers.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CustomerConnection extends Connection<Customer> {

    /**
     * A list of edges.
     */
    @JsonProperty("edges")
    private List<CustomerEdge> edges;

    /**
     * A list of the nodes contained in CustomerEdge.
     */
    @JsonProperty("nodes")
    private List<Customer> nodes;

    /**
     * Information to aid in pagination.
     */
    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<Customer>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<CustomerEdge> getCustomerEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setCustomerEdges(List<CustomerEdge> edges) {
        this.edges = edges;
    }

    public void setNodes(List<Customer> nodes) {
        this.nodes = nodes;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
