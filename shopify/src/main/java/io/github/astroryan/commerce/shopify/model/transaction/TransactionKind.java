package io.github.astroryan.commerce.shopify.model.transaction;

/**
 * The kind of transaction.
 */
public enum TransactionKind {
    AUTHORIZATION,
    CAPTURE,
    CHANGE,
    EMV_AUTHORIZATION,
    REFUND,
    SALE,
    SUGGESTED_REFUND,
    VOID
}
