package io.github.astroryan.commerce.shoplineglobal.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.FulfillmentExtension;

/**
 * The fields of a SHOPLINE global fulfillment that the unified fulfillment does not have. All are read only;
 * the extension is always present on a fulfillment read from the platform and has nothing to set on a request.
 *
 * @param name           {@code name}, such as {@code TU202132481-F1}
 * @param rawStatus      {@code status} as SHOPLINE sent it: {@code success} or {@code cancelled}
 * @param shipmentStatus {@code shipment_status}: {@code out_for_delivery}, {@code delivered}, {@code picked_up}
 *                       or the delivery failure value
 */
public record ShoplineGlobalFulfillment(String name, String rawStatus, String shipmentStatus)
    implements FulfillmentExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_GLOBAL;
    }
}
