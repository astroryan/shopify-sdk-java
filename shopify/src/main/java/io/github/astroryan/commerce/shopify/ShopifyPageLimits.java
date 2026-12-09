package io.github.astroryan.commerce.shopify;

/**
 * How much one request of the adapter asks for. Shopify refuses a query whose requested cost is above
 * 1,000 points, and the cost grows with every nested object of every node, so each list has a largest
 * page, and a product or an order in a list shows only its first variants, images and lines.
 * {@code ShopifyAdapterCostTest} asserts that every list query at its largest page stays within the limit
 * by the estimate of {@code ShopifyQueryCost}; real costs are to be confirmed with a store.
 */
final class ShopifyPageLimits {

    /** Products per page, and what each product of a page shows. */
    static final int PRODUCTS = 20;
    static final int LIST_VARIANTS = 10;
    static final int LIST_IMAGES = 3;

    /** What one product read by its ID shows. */
    static final int GET_VARIANTS = 250;
    static final int GET_IMAGES = 20;

    /** Variants per request of {@code variants().list}. */
    static final int VARIANTS = 250;

    /** Orders per page, and the lines each order of a page shows. */
    static final int ORDERS = 20;
    static final int LIST_LINES = 5;

    /** The lines one order read by its ID shows. */
    static final int GET_LINES = 100;

    static final int CUSTOMERS = 199;

    /** Shopify's own largest page, for lists whose nodes cost one point. */
    static final int PLAIN = 250;

    /** Inventory levels (locations) of one variant. */
    static final int INVENTORY_LEVELS = 50;

    /** Fulfillments of one order and the lines of each; fulfillment orders of one order and the lines of each. */
    static final int FULFILLMENTS = 10;
    static final int FULFILLMENT_LINES = 20;
    static final int FULFILLMENT_ORDERS = 5;
    static final int FULFILLMENT_ORDER_LINES = 50;

    private ShopifyPageLimits() {
    }

    /** The page size to ask for: the caller's, the default when it gave none, never above the largest. */
    static int pageSize(Integer requested, int largest) {
        return requested == null ? largest : Math.max(1, Math.min(requested, largest));
    }
}
