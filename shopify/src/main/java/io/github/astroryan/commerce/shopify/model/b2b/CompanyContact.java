package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.customer.Customer;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a contact in a B2B company.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyContact {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The customer associated with this contact.
     */
    @JsonProperty("customer")
    private Customer customer;

    /**
     * Whether this is the main contact for the company.
     */
    @JsonProperty("isMainContact")
    private Boolean isMainContact;

    /**
     * The title of the contact.
     */
    @JsonProperty("title")
    private String title;

    /**
     * The locale of the contact.
     */
    @JsonProperty("locale")
    private String locale;

    /**
     * The roles assigned to this contact.
     */
    @Deprecated // Not a field of CompanyContact in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("roles")
    private CompanyContactRoleAssignmentConnection roles;

    /**
     * The date and time when the contact was created.
     */
    @JsonProperty("createdAt")
    private DateTime createdAt;

    /**
     * The date and time when the contact was last updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;
}
