package io.github.astroryan.commerce.model;

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;

/**
 * How much of an order has been shipped. On a single {@link Fulfillment}: {@code FULFILLED} when it
 * was shipped, {@code UNFULFILLED} when it exists but was not shipped yet, {@code UNKNOWN} for any
 * other state of the platform, such as a cancelled shipment.
 */
public enum FulfillmentStatus {
    UNFULFILLED, PARTIALLY_FULFILLED, FULFILLED,
    @JsonEnumDefaultValue UNKNOWN
}
