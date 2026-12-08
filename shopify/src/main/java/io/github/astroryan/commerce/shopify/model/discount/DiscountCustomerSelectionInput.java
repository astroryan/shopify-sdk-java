package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Input for customer selection criteria.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountCustomerSelectionInput {

    @JsonProperty("all")
    private Boolean all;

    @JsonProperty("customers")
    private DiscountCustomersInput customers;

    @JsonProperty("customerSegments")
    private DiscountCustomerSegmentsInput customerSegments;
}
