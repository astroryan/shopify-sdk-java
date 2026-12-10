package io.github.astroryan.commerce.cafe24;

import io.github.astroryan.commerce.api.Capabilities;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Fulfillment;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Product;

/** What the unified API can do on Cafe24's Admin API of version 2026-09-01. Fixed; answered without a request. */
final class Cafe24Capabilities {

    static final Capabilities TABLE = Capabilities.builder()
        .supported(Capability.PRODUCT_GET, Capability.PRODUCT_LIST, Capability.PRODUCT_UPDATE, Capability.PRODUCT_DELETE,
            Capability.VARIANT_LIST, Capability.VARIANT_GET, Capability.VARIANT_UPDATE, Capability.VARIANT_DELETE,
            Capability.ORDER_GET, Capability.FULFILLMENT_LIST, Capability.CUSTOMER_DELETE, Capability.STORE_GET)
        .requires(Capability.PRODUCT_CREATE, Cafe24Product.class, "Cafe24Product.supplyPrice is required. At most one "
            + "variant, which gives the price: Cafe24 makes the variants from the product's options")
        .unsupported(Capability.VARIANT_CREATE, "Cafe24 makes the variants from the product's options; change the "
            + "options with the native client (productProducts().putProductsByProductNoOptions)")
        .limited(Capability.INVENTORY_GET, "one level without a location: Cafe24 has no locations")
        .limited(Capability.INVENTORY_SET, "no locations: a locationId is rejected")
        .limited(Capability.INVENTORY_ADJUST, "no locations: a locationId is rejected")
        .unsupported(Capability.LOCATION_LIST, "Cafe24 has no locations")
        .limited(Capability.ORDER_LIST, "the filters updatedAfter, updatedBefore and status are unsupported. A search "
            + "is read in date windows of at most three months, newest first, each counted before its first page; "
            + "without createdAfter it goes back to Cafe24App.ordersSince, or to 2003 when the app names none. "
            + "Inside a window the orders are not sorted here: Cafe24's search has no sort parameter")
        .limited(Capability.ORDER_CANCEL, "the payment gateway is asked to cancel the payment only with refund = true "
            + "(Cafe24 cannot do that for an order paid with several methods); the whole order is cancelled; the items "
            + "are restocked only with restock = true; notifyCustomer = true is rejected")
        .requires(Capability.FULFILLMENT_CREATE, Cafe24Fulfillment.class, "Cafe24Fulfillment.shippingCompanyCode and a "
            + "tracking number are required. A line is a whole order item: a quantity is rejected. trackingUrl and "
            + "notifyCustomer = true are rejected")
        .requires(Capability.FULFILLMENT_UPDATE_TRACKING, Cafe24Fulfillment.class,
            "Cafe24Fulfillment.shippingCompanyCode and a tracking number are required; trackingUrl and "
                + "notifyCustomer = true are rejected")
        .limited(Capability.CUSTOMER_GET, "needs the OAuth scope mall.read_privacy")
        .limited(Capability.CUSTOMER_LIST, "needs the OAuth scope mall.read_privacy")
        .unsupported(Capability.CUSTOMER_CREATE, "members sign up in the storefront; Cafe24's API creates none")
        .unsupported(Capability.CUSTOMER_UPDATE, "not offered: the native client changes personal data "
            + "(privacyCustomersprivacy().putCustomersprivacyByMemberId)")
        .unsupported(Capability.WEBHOOK_LIST, "webhooks are set up for the app in the Cafe24 Developer Center")
        .unsupported(Capability.WEBHOOK_SUBSCRIBE, "webhooks are set up for the app in the Cafe24 Developer Center")
        .unsupported(Capability.WEBHOOK_UNSUBSCRIBE, "webhooks are set up for the app in the Cafe24 Developer Center")
        .build();

    private Cafe24Capabilities() {
    }
}
