package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a role for company contacts.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CompanyContactRole {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the role.
     */
    @JsonProperty("name")
    private String name;

    /**
     * A note about the role.
     */
    @JsonProperty("note")
    private String note;
}
