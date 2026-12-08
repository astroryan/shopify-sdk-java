package io.github.astroryan.commerce.shopify.model.payment;

/**
 * The reason for a dispute.
 */
public enum DisputeReason {
    BANK_CANNOT_PROCESS,
    CREDIT_NOT_PROCESSED,
    CUSTOMER_INITIATED,
    DEBIT_NOT_AUTHORIZED,
    DUPLICATE,
    FRAUDULENT,
    GENERAL,
    INCORRECT_ACCOUNT_DETAILS,
    INSUFFICIENT_FUNDS,
    PRODUCT_NOT_RECEIVED,
    PRODUCT_UNACCEPTABLE,
    SUBSCRIPTION_CANCELED,
    UNRECOGNIZED
}
