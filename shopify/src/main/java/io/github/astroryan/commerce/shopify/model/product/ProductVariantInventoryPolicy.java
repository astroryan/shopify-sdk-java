package io.github.astroryan.commerce.shopify.model.product;

/**
 * Whether customers can place an order for a variant that is out of stock.
 */
public enum ProductVariantInventoryPolicy {
    /**
     * Customers can't buy this product variant after it's out of stock.
     */
    DENY,

    /**
     * Customers can buy this product variant after it's out of stock.
     */
    CONTINUE
}
