package io.github.astroryan.commerce.shopify.model.collection;

/**
 * Specifies the property of a product to match against.
 */
public enum CollectionRuleColumn {
    TAG,
    TITLE,
    TYPE,
    VENDOR,
    VARIANT_PRICE,
    VARIANT_COMPARE_AT_PRICE,
    VARIANT_WEIGHT,
    VARIANT_INVENTORY,
    VARIANT_TITLE,
    IS_PRICE_REDUCED,

    PRODUCT_TAXONOMY_NODE_ID,

    PRODUCT_CATEGORY_ID,

    PRODUCT_CATEGORY_ID_WITH_DESCENDANTS,

    PRODUCT_METAFIELD_DEFINITION,

    VARIANT_METAFIELD_DEFINITION
}
