package io.github.astroryan.commerce.shopify.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Badge type for marketing activity status.
 */
public enum MarketingActivityStatusBadgeType {

    @JsonProperty("ATTENTION")
    ATTENTION,

    @JsonProperty("DEFAULT")
    DEFAULT,

    @JsonProperty("INFO")
    INFO,

    @JsonProperty("SUCCESS")
    SUCCESS,

    @JsonProperty("WARNING")
    WARNING,

    CRITICAL
}
