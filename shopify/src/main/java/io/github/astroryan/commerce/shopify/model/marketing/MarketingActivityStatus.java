package io.github.astroryan.commerce.shopify.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Status of a marketing activity.
 */
public enum MarketingActivityStatus {

    @JsonProperty("ACTIVE")
    ACTIVE,

    @JsonProperty("DELETED")
    DELETED,

    @JsonProperty("DELETED_EXTERNALLY")
    DELETED_EXTERNALLY,

    @JsonProperty("DISCONNECTED")
    DISCONNECTED,

    @JsonProperty("DRAFT")
    DRAFT,

    @JsonProperty("FAILED")
    FAILED,

    @JsonProperty("INACTIVE")
    INACTIVE,

    @JsonProperty("PAUSED")
    PAUSED,

    @JsonProperty("PENDING")
    PENDING,

    @JsonProperty("SCHEDULED")
    SCHEDULED,

    @JsonProperty("UNDEFINED")
    UNDEFINED
}
