package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.api.Capabilities;
import io.github.astroryan.commerce.api.Capability;

/**
 * What SHOPLINE global supports of the unified API: all 29 operations, on Admin REST {@code v20260901}. The
 * table is fixed and answered without a request. A note names what a call must not ask for; the words are
 * the ones the other platforms' tables use for the same limit.
 */
final class ShoplineGlobalCapabilities {

    static final Capabilities TABLE = Capabilities.builder()
        .supported(Capability.PRODUCT_GET, Capability.PRODUCT_LIST, Capability.PRODUCT_UPDATE, Capability.PRODUCT_DELETE)
        .limited(Capability.PRODUCT_CREATE, "prices are in the store's currency: another currency is rejected; at most "
            + ShoplineGlobalProducts.MOST_OPTIONS + " options")
        .limited(Capability.VARIANT_LIST, "read from the product")
        .limited(Capability.VARIANT_GET, "read from the product")
        .supported(Capability.VARIANT_CREATE, Capability.VARIANT_UPDATE, Capability.VARIANT_DELETE)
        .supported(Capability.INVENTORY_GET, Capability.LOCATION_LIST)
        .limited(Capability.INVENTORY_SET, "locationId is required")
        .limited(Capability.INVENTORY_ADJUST, "locationId is required")
        .limited(Capability.ORDER_GET, "one to six requests: SHOPLINE global reads an order through its list, which is "
            + "asked once per shipment and archive state until the order is found")
        .limited(Capability.ORDER_LIST, "the status filter takes OPEN and CANCELLED: SHOPLINE global has no closed"
            + " state for an order, so CLOSED cannot be filtered. The list is read in six parts by shipment and archive"
            + " state: newest first inside a part and on every page, not across the parts")
        .limited(Capability.ORDER_CANCEL, "the payment is refunded only with refund = true, to the original payment"
            + " method; otherwise SHOPLINE is told 'Manual', which moves no money and leaves the refund to the merchant;"
            + " the items are restocked only with restock = true")
        .supported(Capability.FULFILLMENT_LIST)
        .limited(Capability.FULFILLMENT_CREATE, "a line needs a quantity; a tracking company or URL needs a tracking number")
        .limited(Capability.FULFILLMENT_UPDATE_TRACKING, "a tracking number is required; notifyCustomer = true is rejected")
        .supported(Capability.CUSTOMER_GET, Capability.CUSTOMER_LIST, Capability.CUSTOMER_DELETE)
        .limited(Capability.CUSTOMER_CREATE, "fullName cannot be set alone: SHOPLINE global stores firstName and lastName")
        .limited(Capability.CUSTOMER_UPDATE, "fullName cannot be set alone; defaultAddress is rejected (native customerAddress())")
        .supported(Capability.WEBHOOK_LIST, Capability.WEBHOOK_SUBSCRIBE, Capability.WEBHOOK_UNSUBSCRIBE)
        .supported(Capability.STORE_GET)
        .build();

    private ShoplineGlobalCapabilities() {
    }
}
