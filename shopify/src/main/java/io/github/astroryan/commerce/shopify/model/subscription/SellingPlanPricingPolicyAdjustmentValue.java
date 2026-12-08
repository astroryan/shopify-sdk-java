package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Represents the adjustment value for a selling plan pricing policy.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanPricingPolicyAdjustmentValue {

    @JsonProperty("percentage")
    private BigDecimal percentage;

    @JsonProperty("fixedValue")
    private MoneyV2 fixedValue;
}
