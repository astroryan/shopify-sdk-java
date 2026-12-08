package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Input for minimum requirements.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountMinimumRequirementInput {

    @JsonProperty("quantity")
    private DiscountMinimumQuantityInput quantity;

    @JsonProperty("subtotal")
    private DiscountMinimumSubtotalInput subtotal;
}
