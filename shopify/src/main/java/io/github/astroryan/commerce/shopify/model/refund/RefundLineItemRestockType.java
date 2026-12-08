package io.github.astroryan.commerce.shopify.model.refund;

/**
 * The type of restock for a refund line item.
 */
public enum RefundLineItemRestockType {
    CANCEL,
    LEGACY_RESTOCK,
    NO_RESTOCK,
    RETURN
}
