package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.ProductStatus;

import java.util.Locale;
import java.util.Map;

/**
 * The status values of SHOPLINE global and the unified ones, in one place. The platform values are the
 * "valid values" that the descriptions of the stored specification list (it declares no enum); any other
 * value reads as {@code UNKNOWN}, and the raw value is always in the extension of the entity.
 */
final class ShoplineGlobalStatuses {

    private static final Map<String, ProductStatus> PRODUCT = Map.of(
        "active", ProductStatus.ACTIVE,
        "draft", ProductStatus.DRAFT,
        "archived", ProductStatus.ARCHIVED);

    // The field's description says "canceled", its example and the list filter say "cancelled"
    private static final Map<String, OrderStatus> ORDER = Map.of(
        "open", OrderStatus.OPEN,
        "canceled", OrderStatus.CANCELLED,
        "cancelled", OrderStatus.CANCELLED);

    private static final Map<String, PaymentStatus> FINANCIAL = Map.of(
        "unpaid", PaymentStatus.PENDING,
        "pending", PaymentStatus.PENDING,
        "authorized", PaymentStatus.AUTHORIZED,
        "partially_paid", PaymentStatus.PARTIALLY_PAID,
        "paid", PaymentStatus.PAID,
        "partially_refunded", PaymentStatus.PARTIALLY_REFUNDED,
        "refunded", PaymentStatus.REFUNDED);

    private static final Map<String, FulfillmentStatus> ORDER_FULFILLMENT = Map.of(
        "fulfilled", FulfillmentStatus.FULFILLED,
        "partial", FulfillmentStatus.PARTIALLY_FULFILLED);

    private ShoplineGlobalStatuses() {
    }

    static ProductStatus product(String status) {
        return PRODUCT.getOrDefault(key(status), ProductStatus.UNKNOWN);
    }

    /** The value of {@code status} in a product body; null for a status SHOPLINE has no value for. */
    static String product(ProductStatus status) {
        return switch (status) {
            case ACTIVE -> "active";
            case DRAFT -> "draft";
            case ARCHIVED -> "archived";
            default -> null;
        };
    }

    static OrderStatus order(String status) {
        return ORDER.getOrDefault(key(status), OrderStatus.UNKNOWN);
    }

    /**
     * The value of the {@code status} filter of the order list; null for a status it cannot filter by.
     * SHOPLINE has no closed state for an order: the filter knows {@code open}, {@code cancelled} and
     * {@code any}.
     */
    static String orderFilter(OrderStatus status) {
        return switch (status) {
            case OPEN -> "open";
            case CANCELLED -> "cancelled";
            default -> null;
        };
    }

    static PaymentStatus payment(String financialStatus) {
        return FINANCIAL.getOrDefault(key(financialStatus), PaymentStatus.UNKNOWN);
    }

    /** {@code fulfillment_status} of an order: nothing shipped is no value, which one example writes as the text "null". */
    static FulfillmentStatus orderFulfillment(String fulfillmentStatus) {
        String key = key(fulfillmentStatus);
        if (key.isEmpty() || key.equals("null")) {
            return FulfillmentStatus.UNFULFILLED;
        }
        return ORDER_FULFILLMENT.getOrDefault(key, FulfillmentStatus.UNKNOWN);
    }

    /** {@code status} of one fulfillment: {@code success} is a shipment; a cancelled one has no unified value. */
    static FulfillmentStatus fulfillment(String status) {
        return key(status).equals("success") ? FulfillmentStatus.FULFILLED : FulfillmentStatus.UNKNOWN;
    }

    private static String key(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
}
