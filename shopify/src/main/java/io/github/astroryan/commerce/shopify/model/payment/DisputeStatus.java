package io.github.astroryan.commerce.shopify.model.payment;

/**
 * The status of a dispute.
 */
public enum DisputeStatus {
    NEEDS_RESPONSE,
    UNDER_REVIEW,
    @Deprecated // Deprecated by Shopify: CHARGE_REFUNDED is no longer supported.
    CHARGE_REFUNDED,
    ACCEPTED,
    WON,
    LOST,

    PREVENTED
}
