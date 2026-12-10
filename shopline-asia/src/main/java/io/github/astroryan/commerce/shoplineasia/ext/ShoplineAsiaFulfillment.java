package io.github.astroryan.commerce.shoplineasia.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.FulfillmentExtension;

/**
 * The delivery of a SHOPLINE Asia order, which is its one fulfillment. Read only.
 *
 * @param deliveryStatus        {@code order_delivery.status} as the platform writes it: {@code pending},
 *                              {@code shipping}, {@code shipped}, {@code arrived}, {@code collected},
 *                              {@code returning} or {@code returned}
 * @param carrierDeliveryStatus {@code order_delivery.delivery_status}: the state at the carrier
 * @param deliveryOptionId      the delivery option the customer chose
 * @param deliveryPlatform      {@code order_delivery.platform}: the kind of delivery option
 */
public record ShoplineAsiaFulfillment(String deliveryStatus, String carrierDeliveryStatus, String deliveryOptionId,
                                      String deliveryPlatform) implements FulfillmentExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }
}
