package io.github.astroryan.commerce.shopify.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Marketing channel types.
 */
public enum MarketingChannel {

    @JsonProperty("DISPLAY")
    DISPLAY,

    @JsonProperty("EMAIL")
    EMAIL,

    @JsonProperty("REFERRAL")
    REFERRAL,

    @JsonProperty("SEARCH")
    SEARCH,

    @JsonProperty("SOCIAL")
    SOCIAL
}
