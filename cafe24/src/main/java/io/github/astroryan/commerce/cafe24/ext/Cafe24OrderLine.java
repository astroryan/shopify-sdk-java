package io.github.astroryan.commerce.cafe24.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.OrderLineExtension;

/**
 * What a Cafe24 order item has beyond the unified line. Read only.
 *
 * @param orderStatus  the item's status code, such as {@code N20} or {@code C40}: Cafe24 keeps the
 *                     status of an order per item, and the unified statuses are derived from these
 * @param statusCode   {@code N1} normal, {@code N2} exchanged product, {@code C1} cancelled before
 *                     deposit, {@code C2} cancelled before delivery, {@code C3} return, {@code E1} exchange
 * @param claimCode    the cancellation, exchange or return the item is part of
 * @param shippingCode the shipment the item is part of; the ID of the unified fulfillment
 */
public record Cafe24OrderLine(String orderStatus, String statusCode, String claimCode, String shippingCode,
                              String trackingNo) implements OrderLineExtension {

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.CAFE24;
    }
}
