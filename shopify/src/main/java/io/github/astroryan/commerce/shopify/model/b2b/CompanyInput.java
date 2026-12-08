package io.github.astroryan.commerce.shopify.model.b2b;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for creating or updating a company.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CompanyInput {

    /**
     * The name of the company.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The external ID for the company.
     */
    @JsonProperty("externalId")
    private String externalId;

    /**
     * A note about the company.
     */
    @JsonProperty("note")
    private String note;
}
