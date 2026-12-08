package com.shopify.sdk.model.payment;

/**
 * The status of a payout.
 */
public enum PayoutStatus {
    SCHEDULED,
    IN_TRANSIT,
    PAID,
    FAILED,
    CANCELED
}
