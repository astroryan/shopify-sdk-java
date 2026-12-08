package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Input for discount value.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountValueInput {

    @JsonProperty("percentage")
    private BigDecimal percentage;

    @JsonProperty("discountAmount")
    private DiscountAmountInput discountAmount;
}
