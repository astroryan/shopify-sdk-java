package io.github.astroryan.commerce.shopify.model.returns;

/**
 * The status of a return.
 */
public enum ReturnStatus {
    OPEN,
    CLOSED,
    @Deprecated // Not a value of ReturnStatus in the Admin GraphQL API (2026-01 to 2026-10).
    CANCELLED,
    REQUESTED,
    DECLINED,

    CANCELED
}
