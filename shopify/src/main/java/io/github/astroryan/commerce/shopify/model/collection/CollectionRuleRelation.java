package io.github.astroryan.commerce.shopify.model.collection;

/**
 * Specifies the relationship between the column and the condition.
 */
public enum CollectionRuleRelation {
    EQUALS,
    NOT_EQUALS,
    GREATER_THAN,
    LESS_THAN,
    STARTS_WITH,
    ENDS_WITH,
    CONTAINS,
    NOT_CONTAINS,
    IS_SET,
    IS_NOT_SET
}
