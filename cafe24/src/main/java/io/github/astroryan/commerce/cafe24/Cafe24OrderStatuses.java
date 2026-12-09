package io.github.astroryan.commerce.cafe24;

import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The one place that turns Cafe24's order states into the unified ones.
 *
 * <p>Cafe24 keeps the state of an order per item, as a code of one letter and two digits. The codes
 * are the complete list of the {@code order_status} filter of {@code GET /orders} in the committed
 * specification (52 codes; {@code Cafe24OrderStatusesTest} compares). The order itself carries three
 * flags: {@code canceled}, {@code paid} and {@code shipping_status}.
 *
 * <p>Which unified state each code means was decided from the code's description, not confirmed
 * with a mall.
 */
final class Cafe24OrderStatuses {

    /** Where an item stands for the fulfillment of its order. */
    enum Stage {
        /** Ordered and not handed to a carrier. */
        NOT_SHIPPED,
        /** Handed to a carrier, delivered, or already on its way back (a return or an exchange starts after delivery). */
        SHIPPED,
        /** Cancelled: it will not ship and does not count. */
        CANCELLED
    }

    static final Map<String, Stage> ITEM_CODES = codes();

    private Cafe24OrderStatuses() {
    }

    private static Map<String, Stage> codes() {
        Map<String, Stage> codes = new HashMap<>();
        // Awaiting payment (N00, N02, N03), exchanged items to send (N01), in progress, preparing,
        // awaiting shipment, shipment on hold
        for (String code : List.of("N00", "N01", "N02", "N03", "N10", "N20", "N21", "N22")) {
            codes.put(code, Stage.NOT_SHIPPED);
        }
        // In transit, delivered, purchase confirmed
        for (String code : List.of("N30", "N40", "N50")) {
            codes.put(code, Stage.SHIPPED);
        }
        // Cancellation requested, accepted, rejected, in progress, done, and cancelled before payment
        for (String code : List.of("C00", "C10", "C11", "C34", "C35", "C36", "C40", "C41", "C42", "C43", "C47", "C48",
            "C49")) {
            codes.put(code, Stage.CANCELLED);
        }
        // Returns
        for (String code : List.of("R00", "R10", "R11", "R12", "R13", "R20", "R30", "R31", "R34", "R36", "R40", "R41",
            "R42", "R43")) {
            codes.put(code, Stage.SHIPPED);
        }
        // Exchanges
        for (String code : List.of("E00", "E10", "E11", "E12", "E13", "E20", "E30", "E31", "E32", "E33", "E34", "E35",
            "E36", "E40")) {
            codes.put(code, Stage.SHIPPED);
        }
        return Map.copyOf(codes);
    }

    /** {@code canceled}: only {@code T}, the whole order, is CANCELLED; {@code M} (partly) and {@code F} are OPEN. */
    static OrderStatus order(String canceled) {
        if ("T".equals(canceled)) {
            return OrderStatus.CANCELLED;
        }
        return "F".equals(canceled) || "M".equals(canceled) ? OrderStatus.OPEN : OrderStatus.UNKNOWN;
    }

    /** {@code paid}: {@code T} paid, {@code M} partly paid, {@code F} unpaid. */
    static PaymentStatus payment(String paid) {
        if (paid == null) {
            return PaymentStatus.UNKNOWN;
        }
        return switch (paid) {
            case "T" -> PaymentStatus.PAID;
            case "M" -> PaymentStatus.PARTIALLY_PAID;
            case "F" -> PaymentStatus.PENDING;
            default -> PaymentStatus.UNKNOWN;
        };
    }

    /**
     * From the items' codes: all shipped, none, or some. Cancelled items do not count; an order
     * whose items are all cancelled is UNFULFILLED. One code this table does not know makes the
     * result UNKNOWN, and so does an order read without its items.
     */
    static FulfillmentStatus fulfillment(List<String> itemCodes) {
        int shipped = 0;
        int waiting = 0;
        for (String code : itemCodes) {
            Stage stage = code == null ? null : ITEM_CODES.get(code);
            if (stage == null) {
                return FulfillmentStatus.UNKNOWN;
            }
            if (stage == Stage.SHIPPED) {
                shipped++;
            } else if (stage == Stage.NOT_SHIPPED) {
                waiting++;
            }
        }
        if (itemCodes.isEmpty()) {
            return FulfillmentStatus.UNKNOWN;
        }
        if (shipped == 0) {
            return FulfillmentStatus.UNFULFILLED;
        }
        return waiting == 0 ? FulfillmentStatus.FULFILLED : FulfillmentStatus.PARTIALLY_FULFILLED;
    }

    /**
     * A shipment from the states of its items: {@code standby} is not handed over, {@code shipping}
     * and {@code shipped} are.
     */
    static FulfillmentStatus shipment(List<String> states) {
        int shipped = 0;
        int waiting = 0;
        for (String raw : states) {
            String state = raw == null ? "" : raw.trim();
            if (state.equals("shipping") || state.equals("shipped")) {
                shipped++;
            } else if (state.equals("standby")) {
                waiting++;
            } else {
                return FulfillmentStatus.UNKNOWN;
            }
        }
        if (states.isEmpty()) {
            return FulfillmentStatus.UNKNOWN;
        }
        if (shipped == 0) {
            return FulfillmentStatus.UNFULFILLED;
        }
        return waiting == 0 ? FulfillmentStatus.FULFILLED : FulfillmentStatus.PARTIALLY_FULFILLED;
    }
}
