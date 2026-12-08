package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Input for minimum subtotal requirement.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountMinimumSubtotalInput {

    @JsonProperty("greaterThanOrEqualToSubtotal")
    private BigDecimal greaterThanOrEqualToSubtotal;
}
