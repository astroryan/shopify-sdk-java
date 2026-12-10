package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.ProductStatus;

import java.util.List;

/**
 * The one place that maps SHOPLINE Asia's status values to the unified enums and back. The values
 * are the ones {@code spec/openapi.json} lists; any other value reads as {@code UNKNOWN}, and the
 * raw value stays in the extension of the entity.
 *
 * Not confirmed with a live store: which of these values a store really returns, and whether the
 * lists return orders in the state {@code temp} at all.
 */
final class ShoplineAsiaStatuses {

    private ShoplineAsiaStatuses() {
    }

    /** {@code hidden} is a product that is on sale but not listed: it is not what {@code ACTIVE} promises. */
    static ProductStatus product(String raw) {
        return switch (raw == null ? "" : raw) {
            case "active" -> ProductStatus.ACTIVE;
            case "draft", "hidden" -> ProductStatus.DRAFT;
            case "removed" -> ProductStatus.ARCHIVED;
            default -> ProductStatus.UNKNOWN;
        };
    }

    /** The value to write, or null for a status that cannot be written: {@code removed} is set by deleting. */
    static String productToWrite(ProductStatus status) {
        return switch (status) {
            case ACTIVE -> "active";
            case DRAFT -> "draft";
            case ARCHIVED, UNKNOWN -> null;
        };
    }

    static OrderStatus order(String raw) {
        return switch (raw == null ? "" : raw) {
            case "temp", "pending", "confirmed" -> OrderStatus.OPEN;
            case "completed" -> OrderStatus.CLOSED;
            case "cancelled", "removed" -> OrderStatus.CANCELLED;
            default -> OrderStatus.UNKNOWN;
        };
    }

    /**
     * The values of Search Orders' {@code statuses[]} for a unified status; empty for {@code UNKNOWN}.
     * {@code temp} is not among them: Search Orders does not accept it.
     */
    static List<String> ordersToSearch(OrderStatus status) {
        return switch (status) {
            case OPEN -> List.of("pending", "confirmed");
            case CLOSED -> List.of("completed");
            case CANCELLED -> List.of("cancelled", "removed");
            case UNKNOWN -> List.of();
        };
    }

    /** {@code refunding} is still paid: the money has not gone back yet. */
    static PaymentStatus payment(String raw) {
        return switch (raw == null ? "" : raw) {
            case "pending" -> PaymentStatus.PENDING;
            case "completed", "refunding" -> PaymentStatus.PAID;
            case "partially_refunded" -> PaymentStatus.PARTIALLY_REFUNDED;
            case "refunded" -> PaymentStatus.REFUNDED;
            case "failed", "expired" -> PaymentStatus.VOIDED;
            default -> PaymentStatus.UNKNOWN;
        };
    }

    /** Of the order: from {@code order_delivery.status}. An order has one delivery, so it is never partial. */
    static FulfillmentStatus orderFulfillment(String raw) {
        return switch (raw == null ? "" : raw) {
            case "pending" -> FulfillmentStatus.UNFULFILLED;
            case "shipping", "shipped", "arrived", "collected", "returning", "returned" -> FulfillmentStatus.FULFILLED;
            default -> FulfillmentStatus.UNKNOWN;
        };
    }

    /** Of the delivery as a fulfillment: a delivery on its way back is neither shipped nor waiting. */
    static FulfillmentStatus fulfillment(String raw) {
        return switch (raw == null ? "" : raw) {
            case "pending" -> FulfillmentStatus.UNFULFILLED;
            case "shipping", "shipped", "arrived", "collected" -> FulfillmentStatus.FULFILLED;
            default -> FulfillmentStatus.UNKNOWN;
        };
    }

    /** Whether the delivery left {@code pending}, which is when the order has a fulfillment. */
    static boolean shipped(String raw) {
        return raw != null && !raw.equals("pending");
    }
}
