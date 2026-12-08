package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Input for discount amount.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DiscountAmountInput {

    @JsonProperty("amount")
    private BigDecimal amount;

    @JsonProperty("appliesOnEachItem")
    private Boolean appliesOnEachItem;
}
