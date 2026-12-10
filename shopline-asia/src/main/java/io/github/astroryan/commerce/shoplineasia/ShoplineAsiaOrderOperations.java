package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.OrderOperations;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPaging;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPagingLimits;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.CancelOrderRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.GetOrderRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.GetOrdersRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.SearchOrdersRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CancelOrderBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CancelOrderBodyCancelledReason;
import io.github.astroryan.commerce.shoplineasia.openapi.model.GetOrdersResponse;
import io.github.astroryan.commerce.shoplineasia.openapi.model.SearchOrdersStatus;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;

/**
 * Orders of a SHOPLINE Asia store. Lists page by {@code previous_id} and never by {@code page},
 * which the platform removes from the order lists on 2027-04-01.
 */
final class ShoplineAsiaOrderOperations implements OrderOperations {

    private final ShoplineAsiaSupport support;
    private final ShoplineAsiaOrderMapper mapper;

    ShoplineAsiaOrderOperations(ShoplineAsiaSupport support, ShoplineAsiaOrderMapper mapper) {
        this.support = support;
        this.mapper = mapper;
    }

    @Override
    public Mono<Order> get(String orderId) {
        return support.call(Capability.ORDER_GET, () -> support.facts().flatMap(facts ->
            ShoplineAsiaSupport.emptyWhenMissing(read(orderId)).map(order -> mapper.order(order, facts.defaultLanguage()))));
    }

    /**
     * Get Orders applies the four time filters; it has no status filter, so a query with a status
     * goes to Search Orders, which has the same time filters and the same paging. Both apply every
     * filter on the server.
     */
    @Override
    public Mono<Page<Order>> list(OrderQuery query) {
        return support.call(Capability.ORDER_LIST, () -> {
            query.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            List<SearchOrdersStatus> statuses = query.status() == null ? null
                : ShoplineAsiaStatuses.ordersToSearch(query.status()).stream().map(SearchOrdersStatus::fromValue).toList();
            if (statuses != null && statuses.isEmpty()) {
                throw support.invalid("status", query.status() + " is not a status to filter by");
            }
            int pageSize = query.pageSize() == null ? ShoplineAsiaPagingLimits.DEFAULT_PER_PAGE : query.pageSize();
            return support.facts().flatMap(facts -> ShoplineAsiaPaging.page(query.cursor(), pageSize,
                    (previousId, perPage) -> (statuses == null
                        ? support.api.orders().getOrders(GetOrdersRequest.builder()
                            .createdAfter(time(query.createdAfter())).createdBefore(time(query.createdBefore()))
                            .updatedAfter(time(query.updatedAfter())).updatedBefore(time(query.updatedBefore()))
                            .previousId(previousId).perPage(perPage).build())
                        : support.api.orders().searchOrders(SearchOrdersRequest.builder().statuses(statuses)
                            .createdAfter(time(query.createdAfter())).createdBefore(time(query.createdBefore()))
                            .updatedAfter(time(query.updatedAfter())).updatedBefore(time(query.updatedBefore()))
                            .previousId(previousId).perPage(perPage).build()))
                        .map(ShoplineAsiaOrderOperations::items),
                    io.github.astroryan.commerce.shoplineasia.openapi.model.Order::getId)
                .map(page -> new Page<>(
                    page.items().stream().map(order -> mapper.order(order, facts.defaultLanguage())).toList(),
                    page.nextCursor())));
        });
    }

    /**
     * Cancels, then reads the order, because the answer to the cancellation is not the order (two
     * requests; when the read fails the order is cancelled all the same, and {@code get} shows it).
     * The cancellation is not sent again after a server error.
     *
     * <p>{@code refund_order} and {@code mail_notify} are always sent, because the platform's default
     * of both is "yes": the payment is refunded only with {@code refund = true}, and the customer
     * gets a mail only with {@code notifyCustomer = true}. What the unified request cannot change:
     * the items go back to inventory, and credits and member points are not given back.
     * {@code restock = false} is therefore refused before anything is sent.
     */
    @Override
    public Mono<Order> cancel(String orderId, CancelOrder request) {
        return support.call(Capability.ORDER_CANCEL, () -> {
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (Boolean.FALSE.equals(request.restock())) {
                throw support.invalid("restock", "SHOPLINE Asia returns the items of a cancelled order to inventory and "
                    + "has no switch for it");
            }
            CancelOrderBody body = CancelOrderBody.builder()
                .cancelledReason(request.reason() == null ? null
                    : CancelOrderBodyCancelledReason.builder().message(request.reason()).build())
                .refundOrder(Boolean.TRUE.equals(request.refund()))
                .mailNotify(Boolean.TRUE.equals(request.notifyCustomer()))
                .build();
            return support.facts().flatMap(facts -> support.api.orders()
                .cancelOrder(CancelOrderRequest.builder().orderId(orderId).body(body).build())
                .then(read(orderId))
                .map(order -> mapper.order(order, facts.defaultLanguage())));
        });
    }

    /** The native order, for the fulfillment operations too. */
    Mono<io.github.astroryan.commerce.shoplineasia.openapi.model.Order> read(String orderId) {
        return support.api.orders().getOrder(GetOrderRequest.builder().id(orderId).build());
    }

    private static List<io.github.astroryan.commerce.shoplineasia.openapi.model.Order> items(GetOrdersResponse response) {
        return response.getItems() == null ? List.of() : response.getItems();
    }

    /** The filters want UTC: {@code 2026-11-02T03:04:05Z}. */
    private static String time(Instant instant) {
        return instant == null ? null : instant.toString();
    }
}
