package io.github.astroryan.commerce.shopify.model.b2b;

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
 * An auto-generated type for paginating through multiple Companies.
 */
@Getter
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CompanyConnection extends Connection<Company> {

    @JsonProperty("edges")
    private List<CompanyEdge> edges;

    @JsonProperty("nodes")
    private List<Company> nodes;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @Override
    @JsonIgnore
    public List<Edge<Company>> getEdges() {
        return edges != null ? List.copyOf(edges) : List.of();
    }

    public List<CompanyEdge> getCompanyEdges() {
        return edges;
    }

    @JsonSetter("edges")
    public void setCompanyEdges(List<CompanyEdge> edges) {
        this.edges = edges;
    }

    public void setNodes(List<Company> nodes) {
        this.nodes = nodes;
    }

    public void setPageInfo(PageInfo pageInfo) {
        this.pageInfo = pageInfo;
    }
}
