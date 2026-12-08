package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for the buyers who can use a discount. It replaces the customerSelection input.
 * Exactly one of the fields must be set.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DiscountContextInput {

    /**
     * Set to "ALL" to make the discount available to all buyers.
     */
    @JsonProperty("all")
    private String all;

    @JsonProperty("customers")
    private DiscountCustomersInput customers;

    @JsonProperty("customerSegments")
    private DiscountCustomerSegmentsInput customerSegments;
}
