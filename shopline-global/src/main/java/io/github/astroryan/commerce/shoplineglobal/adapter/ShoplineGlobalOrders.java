package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.OrderOperations;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineglobal.admin.ShoplineGlobalLinkHeader;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.OrderManagementApi.CancelOrderRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.OrderManagementApi.GetOrdersRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CancelOrderBody;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

/**
 * Orders on Admin REST. SHOPLINE global has no operation that reads one order
 * ({@code /orders/{id}.json} takes only {@code PUT} and {@code DELETE}): an order is read through the list,
 * filtered by its ID.
 */
final class ShoplineGlobalOrders implements OrderOperations {

    /**
     * The {@code status} filter value for "every order". Without the parameter SHOPLINE's default applies,
     * which the specification does not state.
     */
    static final String ANY_STATUS = "any";

    private final ShoplineGlobalContext context;

    ShoplineGlobalOrders(ShoplineGlobalContext context) {
        this.context = context;
    }

    /** One request: {@code GET /orders.json?ids=..&status=any}. An empty list is an order that does not exist. */
    @Override
    public Mono<Order> get(String orderId) {
        return context.mono(Capability.ORDER_GET, () -> ShoplineGlobalContext.emptyWhenMissing(context.api.orderManagement()
                .getOrders(GetOrdersRequest.builder().ids(orderId).status(ANY_STATUS).build()))
            .flatMap(response -> Mono.justOrEmpty(response.getOrders() == null ? null : response.getOrders().stream()
                .filter(order -> orderId.equals(order.getId())).findFirst().orElse(null)))
            .map(order -> ShoplineGlobalOrderMapper.order(context, order)));
    }

    /**
     * One page of at most 100 orders; the cursor is the {@code page_info} of SHOPLINE's {@code link} header,
     * and a request with a cursor carries no filter, because the cursor holds them. The status filter takes
     * {@code OPEN} and {@code CANCELLED}; {@code CLOSED} is refused, because SHOPLINE global has no such state.
     */
    @Override
    public Mono<Page<Order>> list(OrderQuery query) {
        return context.mono(Capability.ORDER_LIST, () -> {
            context.reportIgnored(query.scope());
            String status = ANY_STATUS;
            if (query.status() != null) {
                status = ShoplineGlobalStatuses.orderFilter(query.status());
                if (status == null) {
                    throw context.unsupported(Capability.ORDER_LIST, "The filter status = " + query.status() + " cannot be"
                        + " applied by SHOPLINE global: its order list filters by open and cancelled only");
                }
            }
            GetOrdersRequest.Builder request = GetOrdersRequest.builder()
                .limit(ShoplineGlobalPagingLimits.limit(query.pageSize(), ShoplineGlobalPagingLimits.ORDERS));
            if (query.cursor() != null) {
                request.pageInfo(query.cursor());
            } else {
                request.status(status)
                    .createdAtMin(ShoplineGlobalValues.parameter(query.createdAfter()))
                    .createdAtMax(ShoplineGlobalValues.parameter(query.createdBefore()))
                    .updatedAtMin(ShoplineGlobalValues.parameter(query.updatedAfter()))
                    .updatedAtMax(ShoplineGlobalValues.parameter(query.updatedBefore()));
            }
            return context.api.orderManagement().getOrdersWithResponse(request.build()).map(response -> {
                List<Order> orders = new ArrayList<>();
                if (response.body() != null && response.body().getOrders() != null) {
                    response.body().getOrders().forEach(order -> orders.add(ShoplineGlobalOrderMapper.order(context, order)));
                }
                return new Page<>(orders, ShoplineGlobalLinkHeader.nextPageInfo(response));
            });
        });
    }

    /**
     * One request: {@code POST /orders/{id}/cancel.json} with the reason, {@code restock} and {@code email}
     * (notify the customer). How a paid order is refunded is SHOPLINE's default for the payment channel; the
     * native client takes {@code refund_type}. Not sent again after an HTTP 5xx; read the order to find out
     * whether it was cancelled.
     */
    @Override
    public Mono<Order> cancel(String orderId, CancelOrder request) {
        return context.mono(Capability.ORDER_CANCEL, () -> {
            context.reportIgnored(request.scope());
            CancelOrderBody body = CancelOrderBody.builder()
                .cancelReason(request.reason())
                .restock(request.restock())
                .email(request.notifyCustomer())
                .build();
            return context.api.orderManagement().cancelOrder(CancelOrderRequest.builder().id(orderId).body(body).build())
                .map(response -> ShoplineGlobalOrderMapper.order(context, response.getOrder()));
        });
    }
}
