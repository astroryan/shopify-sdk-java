package com.shopify.sdk.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a marketing budget.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketingBudget {

    @JsonProperty("budgetType")
    private MarketingBudgetType budgetType;

    @JsonProperty("total")
    private MoneyV2 total;
}
