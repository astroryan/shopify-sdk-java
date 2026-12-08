package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * An edge in a company contact role assignment connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyContactRoleAssignmentEdge {

    @JsonProperty("node")
    private CompanyContactRoleAssignment node;

    @JsonProperty("cursor")
    private String cursor;
}
