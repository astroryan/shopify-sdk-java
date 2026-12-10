package io.github.astroryan.commerce.model;

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;

/** The webhook topics that have a counterpart on more than one platform (design section 5.9). */
public enum WebhookTopic {
    ORDER_CREATED, ORDER_UPDATED, ORDER_PAID, ORDER_CANCELLED, ORDER_FULFILLED,
    PRODUCT_CREATED, PRODUCT_UPDATED, PRODUCT_DELETED,
    CUSTOMER_CREATED, CUSTOMER_UPDATED, CUSTOMER_DELETED,
    INVENTORY_UPDATED,
    APP_UNINSTALLED,
    /** A platform topic without a unified counterpart; the raw topic says which. */
    @JsonEnumDefaultValue UNKNOWN
}
