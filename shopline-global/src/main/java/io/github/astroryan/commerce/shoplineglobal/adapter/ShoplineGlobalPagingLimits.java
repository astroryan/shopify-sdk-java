package io.github.astroryan.commerce.shoplineglobal.adapter;

/**
 * The largest {@code limit} of each list the adapter reads, from the "value range" of the parameter in the
 * stored specification. A larger page size of the caller is reduced to it.
 */
final class ShoplineGlobalPagingLimits {

    /** {@code GET /products/products.json}: 1 to 50. */
    static final int PRODUCTS = 50;
    /** {@code GET /orders.json}: 1 to 100. */
    static final int ORDERS = 100;
    /** {@code GET /v2/customers.json}: 1 to 250. */
    static final int CUSTOMERS = 250;

    private ShoplineGlobalPagingLimits() {
    }

    /** The {@code limit} parameter: null (the platform's default) when the caller names no page size. */
    static String limit(Integer pageSize, int maximum) {
        return pageSize == null ? null : String.valueOf(Math.min(pageSize, maximum));
    }
}
