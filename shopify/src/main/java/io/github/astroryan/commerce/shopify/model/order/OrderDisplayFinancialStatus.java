package io.github.astroryan.commerce.shopify.model.order;

/**
 * The order's financial status as displayed to the merchant (Order.displayFinancialStatus).
 */
public enum OrderDisplayFinancialStatus {
    /**
     * Displayed as Pending.
     */
    PENDING,

    /**
     * Displayed as Authorized.
     */
    AUTHORIZED,

    /**
     * Displayed as Partially paid.
     */
    PARTIALLY_PAID,

    /**
     * Displayed as Partially refunded.
     */
    PARTIALLY_REFUNDED,

    /**
     * Displayed as Voided.
     */
    VOIDED,

    /**
     * Displayed as Paid.
     */
    PAID,

    /**
     * Displayed as Refunded.
     */
    REFUNDED,

    /**
     * Displayed as Expired.
     */
    EXPIRED
}
