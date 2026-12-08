package io.github.astroryan.commerce.shopify.model.transaction;

/**
 * The status of a transaction.
 */
public enum TransactionStatus {
    AWAITING_RESPONSE,
    ERROR,
    FAILURE,
    PENDING,
    SUCCESS,
    UNKNOWN
}
