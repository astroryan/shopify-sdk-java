package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A connection for company contact role assignments.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyContactRoleAssignmentConnection {

    @JsonProperty("edges")
    private List<CompanyContactRoleAssignmentEdge> edges;

    @JsonProperty("nodes")
    private List<CompanyContactRoleAssignment> nodes;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;
}
