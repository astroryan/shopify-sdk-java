package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.api.Capabilities;
import io.github.astroryan.commerce.api.Capability;

/**
 * What SHOPLINE global supports of the unified API: all 29 operations, on Admin REST {@code v20260901}. The
 * table is fixed and answered without a request.
 */
final class ShoplineGlobalCapabilities {

    static final Capabilities TABLE = Capabilities.builder()
        .supported(Capability.PRODUCT_GET, Capability.PRODUCT_LIST, Capability.PRODUCT_CREATE,
            Capability.PRODUCT_UPDATE, Capability.PRODUCT_DELETE)
        .supported(Capability.VARIANT_LIST, Capability.VARIANT_GET, Capability.VARIANT_CREATE,
            Capability.VARIANT_UPDATE, Capability.VARIANT_DELETE)
        .supported(Capability.INVENTORY_GET, Capability.INVENTORY_SET, Capability.INVENTORY_ADJUST,
            Capability.LOCATION_LIST)
        .supported(Capability.ORDER_GET, Capability.ORDER_CANCEL)
        .limited(Capability.ORDER_LIST, "the status filter takes OPEN and CANCELLED: SHOPLINE global has no closed"
            + " state for an order, so CLOSED cannot be filtered")
        .supported(Capability.FULFILLMENT_LIST, Capability.FULFILLMENT_CREATE, Capability.FULFILLMENT_UPDATE_TRACKING)
        .supported(Capability.CUSTOMER_GET, Capability.CUSTOMER_LIST, Capability.CUSTOMER_CREATE,
            Capability.CUSTOMER_UPDATE, Capability.CUSTOMER_DELETE)
        .supported(Capability.WEBHOOK_LIST, Capability.WEBHOOK_SUBSCRIBE, Capability.WEBHOOK_UNSUBSCRIBE)
        .supported(Capability.STORE_GET)
        .build();

    private ShoplineGlobalCapabilities() {
    }
}
