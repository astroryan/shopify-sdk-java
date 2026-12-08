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
 * An auto-generated type for paginating through multiple Blogs.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class BlogConnection extends Connection<Blog> {

    /**
     * A list of edges.
     */
    @JsonProperty("edges")
    private List<BlogEdge> edges;

    /**
     * A list of the nodes contained in BlogEdge.
     */
    @JsonProperty("nodes")
    private List<Blog> nodes;

    /**
     * Information to aid in pagination.
     */
    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<Blog>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<BlogEdge> getBlogEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setBlogEdges(List<BlogEdge> edges) {
        this.edges = edges;
    }

    public void setNodes(List<Blog> nodes) {
        this.nodes = nodes;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
