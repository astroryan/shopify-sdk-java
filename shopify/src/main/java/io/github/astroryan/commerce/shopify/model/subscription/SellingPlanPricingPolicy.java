package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Represents a pricing policy for a selling plan.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanPricingPolicy {

    @JsonProperty("adjustmentType")
    private SellingPlanPricingPolicyAdjustmentType adjustmentType;

    @JsonProperty("adjustmentValue")
    private SellingPlanPricingPolicyAdjustmentValue adjustmentValue;
}
