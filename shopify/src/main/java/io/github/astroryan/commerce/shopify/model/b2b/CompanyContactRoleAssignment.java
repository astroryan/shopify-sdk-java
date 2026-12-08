package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a role assignment for a company contact.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyContactRoleAssignment {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The role.
     */
    @JsonProperty("role")
    private CompanyContactRole role;

    /**
     * The company.
     */
    @JsonProperty("company")
    private Company company;

    /**
     * The company location.
     */
    @JsonProperty("companyLocation")
    private CompanyLocation companyLocation;
}
