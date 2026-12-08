package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.annotation.JsonSetter;
import io.github.astroryan.commerce.shopify.model.common.Connection;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import io.github.astroryan.commerce.shopify.model.metafield.Metafield;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * An auto-generated type for paginating through customer metafields.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CustomerMetafieldConnection extends Connection<Metafield> {

    /**
     * A list of edges.
     */
    @JsonProperty("edges")
    private List<CustomerMetafieldEdge> edges;

    /**
     * A list of the nodes contained in the edges.
     */
    @JsonProperty("nodes")
    private List<Metafield> nodes;

    /**
     * Information to aid in pagination.
     */
    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<Metafield>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<CustomerMetafieldEdge> getMetafieldEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setMetafieldEdges(List<CustomerMetafieldEdge> edges) {
        this.edges = edges;
    }

    public void setNodes(List<Metafield> nodes) {
        this.nodes = nodes;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
