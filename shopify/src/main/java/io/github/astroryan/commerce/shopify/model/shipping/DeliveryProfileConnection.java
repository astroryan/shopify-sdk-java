package io.github.astroryan.commerce.shopify.model.shipping;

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
 * An auto-generated type for paginating through multiple DeliveryProfiles.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class DeliveryProfileConnection extends Connection<DeliveryProfile> {

    /**
     * A list of edges.
     */
    @JsonProperty("edges")
    private List<DeliveryProfileEdge> edges;

    /**
     * A list of the nodes contained in DeliveryProfileEdge.
     */
    @JsonProperty("nodes")
    private List<DeliveryProfile> nodes;

    /**
     * Information to aid in pagination.
     */
    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<DeliveryProfile>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<DeliveryProfileEdge> getDeliveryProfileEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setDeliveryProfileEdges(List<DeliveryProfileEdge> edges) {
        this.edges = edges;
    }

    public void setNodes(List<DeliveryProfile> nodes) {
        this.nodes = nodes;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
