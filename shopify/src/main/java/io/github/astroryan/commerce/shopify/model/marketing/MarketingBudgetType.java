package com.shopify.sdk.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Marketing budget types.
 */
public enum MarketingBudgetType {

    @JsonProperty("DAILY")
    DAILY,

    @JsonProperty("LIFETIME")
    LIFETIME
}
