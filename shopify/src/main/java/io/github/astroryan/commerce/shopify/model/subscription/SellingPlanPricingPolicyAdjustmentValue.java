package com.shopify.sdk.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.MoneyV2;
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
