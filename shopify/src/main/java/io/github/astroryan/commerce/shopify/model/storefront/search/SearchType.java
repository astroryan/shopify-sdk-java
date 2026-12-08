package io.github.astroryan.commerce.shopify.model.storefront.search;

/**
 * Types of resources that can be searched with predictive search.
 * The values are those of the Storefront API enum {@code PredictiveSearchType}.
 */
public enum SearchType {
    PRODUCT,
    COLLECTION,
    ARTICLE,
    PAGE,
    QUERY
}
