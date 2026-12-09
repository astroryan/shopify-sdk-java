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
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Orders. {@code get} and {@code list} are one request each. The filters of a list are sent to Shopify
 * in its search syntax; none is applied here.
 *
 * <p>{@code cancel} is the mutation {@code orderCancel}, which Shopify runs as a job: the order comes
 * back with the job's result when the job has finished by then, otherwise it is read once more and
 * returned as it is at that moment, which may be not yet cancelled. No refund is made. The mutation
 * carries no idempotency key and is not sent again after an HTTP 5xx; {@code get} shows whether the
 * order was cancelled.
 */
final class ShopifyOrderOperations implements OrderOperations {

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
            AdminMutations.OrderCancelMutation cancel = AdminMutations
                .orderCancel(orderId, Boolean.TRUE.equals(request.restock()), reason)
                .select(payload -> payload.jobResult(result -> result.done()
                    .order(order -> ShopifyMapping.order(order, ShopifyPageLimits.GET_LINES))));
            if (request.notifyCustomer() != null) {
                cancel.notifyCustomer(request.notifyCustomer());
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

    /** One of Shopify's reasons by its name in any case; without a reason, {@code OTHER}. */
    private OrderCancelReason reason(String reason) {
        if (reason == null || reason.isBlank()) {
            return OrderCancelReason.OTHER;
        }
        try {
            OrderCancelReason known = OrderCancelReason.valueOf(reason.trim().toUpperCase(Locale.ROOT));
            if (known != OrderCancelReason.UNKNOWN_TO_SDK) {
                return known;
            }
        } catch (IllegalArgumentException e) {
            // refused below
        }
        throw client.invalid("reason", "must be one of CUSTOMER, DECLINED, FRAUD, INVENTORY, STAFF, OTHER");
    }
}
