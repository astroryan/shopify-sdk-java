package io.github.astroryan.commerce.shopify.model.onlinestore;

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
 * An auto-generated type for paginating through multiple Themes.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ThemeConnection extends Connection<Theme> {

    /**
     * A list of edges.
     */
    @JsonProperty("edges")
    private List<ThemeEdge> edges;

    /**
     * A list of the nodes contained in ThemeEdge.
     */
    @JsonProperty("nodes")
    private List<Theme> nodes;

    /**
     * Information to aid in pagination.
     */
    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<Theme>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<ThemeEdge> getThemeEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setThemeEdges(List<ThemeEdge> edges) {
        this.edges = edges;
    }

    public void setNodes(List<Theme> nodes) {
        this.nodes = nodes;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
