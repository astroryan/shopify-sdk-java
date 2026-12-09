package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.OrderOperations;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.OrderCancelReason;
import io.github.astroryan.commerce.shopify.admin.v2026_10.OrderCancelRefundMethodInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.OrderSortKeys;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Orders. {@code get} and {@code list} are one request each. The filters of a list are sent to Shopify
 * in its search syntax; none is applied here. A list is sorted by the time of creation, newest first.
 *
 * <p>{@code cancel} is the mutation {@code orderCancel}, which Shopify runs as a job: the order comes
 * back with the job's result when the job has finished by then, otherwise it is read once more and
 * returned as it is at that moment, which may be not yet cancelled. The payment is refunded, to the
 * original payment methods, only when the request says {@code refund = true}; the customer is told only
 * with {@code notifyCustomer = true}; both are sent as "no" otherwise. Shopify voids an authorized
 * payment whatever is asked. The items go
 * back into inventory only when the request says {@code restock = true}. The reason is free text: the
 * name of one of Shopify's six reasons is sent as that reason, any other text as {@code OTHER} with the
 * text as the staff note. The mutation carries no idempotency key and is not sent again after an HTTP
 * 5xx; {@code get} shows whether the order was cancelled.
 */
final class ShopifyOrderOperations implements OrderOperations {

    /** {@code staffNote} of {@code orderCancel}: "Maximum length of 255 characters". */
    static final int STAFF_NOTE_LENGTH = 255;

    private final ShopifyCommerceClient client;

    ShopifyOrderOperations(ShopifyCommerceClient client) {
        this.client = client;
    }

    @Override
    public Mono<Order> get(String orderId) {
        return client.call(Capability.ORDER_GET, () -> read(orderId));
    }

    private Mono<Order> read(String orderId) {
        return client.execute(AdminQueries.order(orderId)
                .select(order -> ShopifyMapping.order(order, ShopifyPageLimits.GET_LINES)))
            .map(order -> ShopifyMapping.order(client.store(), order));
    }

    @Override
    public Mono<Page<Order>> list(OrderQuery query) {
        return client.call(Capability.ORDER_LIST, () -> {
            client.ignoreForeign(query.scope());
            String search = search(query);
            AdminQueries.OrdersQuery orders = AdminQueries.orders()
                .first(ShopifyPageLimits.pageSize(query.pageSize(), ShopifyPageLimits.ORDERS))
                // newest first; Shopify's own default is the time of processing, oldest first
                .sortKey(OrderSortKeys.CREATED_AT).reverse(true)
                .select(order -> ShopifyMapping.order(order, ShopifyPageLimits.LIST_LINES));
            if (query.cursor() != null) {
                orders.after(query.cursor());
            }
            if (search != null) {
                orders.query(search);
            }
            return client.page(orders, order -> ShopifyMapping.order(client.store(), order));
        });
    }

    /** The filters in Shopify's search syntax; null without a filter. Both ends of a time range are included. */
    private String search(OrderQuery query) {
        List<String> terms = new ArrayList<>();
        time(terms, "created_at:>=", query.createdAfter());
        time(terms, "created_at:<=", query.createdBefore());
        time(terms, "updated_at:>=", query.updatedAfter());
        time(terms, "updated_at:<=", query.updatedBefore());
        if (query.status() != null) {
            terms.add("status:" + switch (query.status()) {
                case OPEN -> "open";
                case CLOSED -> "closed";
                case CANCELLED -> "cancelled";
                case UNKNOWN -> throw client.invalid("status", "must be OPEN, CLOSED or CANCELLED");
            });
        }
        return terms.isEmpty() ? null : String.join(" ", terms);
    }

    private static void time(List<String> terms, String term, Instant time) {
        if (time != null) {
            terms.add(term + "'" + time + "'");
        }
    }

    @Override
    public Mono<Order> cancel(String orderId, CancelOrder request) {
        return client.call(Capability.ORDER_CANCEL, () -> {
            client.ignoreForeign(request.scope());
            OrderCancelReason reason = reason(request.reason());
            String staffNote = reason == OrderCancelReason.OTHER ? staffNote(request.reason()) : null;
            AdminMutations.OrderCancelMutation cancel = AdminMutations
                .orderCancel(orderId, Boolean.TRUE.equals(request.restock()), reason)
                .select(payload -> payload.jobResult(result -> result.done()
                    .order(order -> ShopifyMapping.order(order, ShopifyPageLimits.GET_LINES))))
                // Both are always sent, so that "not asked for" is a "no" and not Shopify's default of the day
                .refundMethod(OrderCancelRefundMethodInput.builder()
                    .originalPaymentMethodsRefund(Boolean.TRUE.equals(request.refund())).build())
                .notifyCustomer(Boolean.TRUE.equals(request.notifyCustomer()));
            if (staffNote != null) {
                cancel.staffNote(staffNote);
            }
            return client.execute(cancel).flatMap(payload -> {
                var result = payload.jobResult();
                if (result != null && result.order() != null && result.order().cancelledAt() != null) {
                    return Mono.just(ShopifyMapping.order(client.store(), result.order()));
                }
                // The job has not finished: the order as it is now
                return client.required(read(orderId), "order " + orderId);
            });
        });
    }

    /**
     * Shopify's reason for the unified one, which is free text: a text that is the name of one of Shopify's
     * reasons in any case ({@code CUSTOMER}, {@code DECLINED}, {@code FRAUD}, {@code INVENTORY}, {@code STAFF},
     * {@code OTHER}) is that reason; any other text, and no text, is {@code OTHER}.
     */
    private static OrderCancelReason reason(String reason) {
        if (reason == null || reason.isBlank()) {
            return OrderCancelReason.OTHER;
        }
        try {
            OrderCancelReason known = OrderCancelReason.valueOf(reason.trim().toUpperCase(Locale.ROOT));
            return known != OrderCancelReason.UNKNOWN_TO_SDK ? known : OrderCancelReason.OTHER;
        } catch (IllegalArgumentException e) {
            return OrderCancelReason.OTHER;
        }
    }

    /** The text of a reason that is none of Shopify's names: it is kept as the staff note of the cancellation. */
    private String staffNote(String reason) {
        if (reason == null || reason.isBlank() || reason.trim().equalsIgnoreCase(OrderCancelReason.OTHER.name())) {
            return null;
        }
        if (reason.length() > STAFF_NOTE_LENGTH) {
            throw client.invalid("reason", "is longer than the " + STAFF_NOTE_LENGTH + " characters of a staff note, where Shopify "
                + "keeps a reason that is not one of CUSTOMER, DECLINED, FRAUD, INVENTORY, STAFF, OTHER");
        }
        return reason;
    }
}
