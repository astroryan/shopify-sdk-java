package io.github.astroryan.commerce.shoplineasia.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.OrderExtension;

import java.util.List;

/**
 * What a SHOPLINE Asia order has beyond the unified {@code Order}. Read only: the unified API
 * creates no orders.
 *
 * @param rawStatus             {@code temp}, {@code pending}, {@code confirmed}, {@code completed},
 *                              {@code cancelled} or {@code removed}
 * @param paymentStatus         {@code order_payment.status} as the platform writes it
 * @param deliveryStatus        {@code order_delivery.status} as the platform writes it
 * @param carrierDeliveryStatus {@code order_delivery.delivery_status}: the state at the carrier
 * @param createdBy             the channel that created the order ({@code shop}, {@code admin}, {@code openapi}, {@code pos} …)
 * @param orderSource           the type of {@code order_source}
 * @param refOrderId            the ID a third party stored on the order
 * @param invoiceNumber         {@code invoice.invoice_number}
 * @param district              of the delivery address, like {@code layer1} to {@code layer3} and {@code logisticCodes}
 */
public record ShoplineAsiaOrder(String rawStatus, String paymentStatus, String deliveryStatus,
                                String carrierDeliveryStatus, String createdBy, String orderSource, String refOrderId,
                                String invoiceNumber, String parentOrderId, String district, String layer1,
                                String layer2, String layer3, List<String> logisticCodes) implements OrderExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }
}
