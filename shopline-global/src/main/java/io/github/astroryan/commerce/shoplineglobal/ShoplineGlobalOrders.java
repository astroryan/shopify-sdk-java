package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.OrderOperations;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.paging.OffsetCursor;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineglobal.admin.ShoplineGlobalLinkHeader;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.OrderManagementApi.CancelOrderRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.OrderManagementApi.GetOrdersRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CancelOrderBody;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

/**
 * Orders on Admin REST. SHOPLINE global has no operation that reads one order
 * ({@code /orders/{id}.json} takes only {@code PUT} and {@code DELETE}): an order is read through the list,
 * filtered by its ID.
 *
 * <p><b>The list hides orders unless it is asked for them.</b> The specification of {@code GET /orders.json}
 * gives {@code fulfillment_status} the default {@code unshipped} and {@code hidden_order} (archived) the
 * default {@code false}, has no value for "all" in either, and refuses a value it does not list. So every
 * read here names both parameters and asks once for each of the six combinations ({@link #SLICES}), one after
 * the other; the six answers do not overlap.
 */
final class ShoplineGlobalOrders implements OrderOperations {

    /**
     * The {@code status} filter value for "every order". Without the parameter SHOPLINE's default applies,
     * which the specification does not state.
     */
    static final String ANY_STATUS = "any";

    /** {@code sort_condition}: by the time the order was placed, newest first. */
    static final String NEWEST_FIRST = "order_at:desc";

    /** {@code refund_type}: the payment is refunded to the method it was made with. */
    static final String REFUND_TO_ORIGINAL_PAYMENT = "OriginalPayment Refund";
    /**
     * {@code refund_type}: no money is moved; SHOPLINE notes that the merchant refunds by hand. The API has no
     * value for "no refund", and without the field a PayPal payment is refunded.
     */
    static final String NO_REFUND_BY_SHOPLINE = "Manual";

    /**
     * One combination of the two parameters whose defaults leave orders out.
     *
     * @param fulfillmentStatus {@code unshipped}, {@code partial} or {@code shipped}
     * @param hiddenOrder       {@code true} for the archived orders
     */
    record Slice(String fulfillmentStatus, String hiddenOrder) {
    }

    /**
     * Every order is in exactly one of these. The order of the entries is the order a list is read in, and the
     * order {@code get} looks in: what is still to be shipped first. To confirm with a store: when the two
     * defaults turn out not to apply, one entry with two nulls makes every read one request again.
     */
    static final List<Slice> SLICES = List.of(
        new Slice("unshipped", "false"), new Slice("partial", "false"), new Slice("shipped", "false"),
        new Slice("unshipped", "true"), new Slice("partial", "true"), new Slice("shipped", "true"));

    private final ShoplineGlobalContext context;

    ShoplineGlobalOrders(ShoplineGlobalContext context) {
        this.context = context;
    }

    /**
     * {@code GET /orders.json?ids=..&status=any} for one slice after the other until the order is found: one
     * request for an order of which nothing is shipped, up to six for another one, and six for an order that
     * does not exist, which is an empty list in each.
     */
    @Override
    public Mono<Order> get(String orderId) {
        return context.mono(Capability.ORDER_GET, () -> Flux.fromIterable(SLICES)
            .concatMap(slice -> ShoplineGlobalContext.emptyWhenMissing(context.api.orderManagement()
                    .getOrders(GetOrdersRequest.builder().ids(orderId).status(ANY_STATUS)
                        .fulfillmentStatus(slice.fulfillmentStatus()).hiddenOrder(slice.hiddenOrder()).build()))
                .flatMap(response -> Mono.justOrEmpty(response.getOrders() == null ? null : response.getOrders().stream()
                    .filter(order -> orderId.equals(order.getId())).findFirst().orElse(null))), 1)
            .next()
            .map(order -> ShoplineGlobalOrderMapper.order(context, order)));
    }

    /**
     * One page of at most 100 orders. The orders come slice by slice ({@link #SLICES}), newest first inside a
     * slice, so a page is newest first and the list as a whole is not. A page is never empty while orders are
     * left: an empty slice is passed over in the same call, which then costs one request per slice it passes.
     *
     * <p>The cursor names the slice and holds the {@code page_info} of SHOPLINE's {@code link} header; a
     * request with a {@code page_info} carries no filter, because it holds them, and the first request of a
     * slice takes the filters from the query, which must be the one the cursor came from. The status filter
     * takes {@code OPEN} and {@code CANCELLED}; {@code CLOSED} is refused, because SHOPLINE global has no such
     * state.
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
            if (query.cursor() == null) {
                return page(query, status, 0, null);
            }
            OffsetCursor cursor;
            try {
                cursor = OffsetCursor.decode(query.cursor());
            } catch (IllegalArgumentException e) {
                throw context.invalid("cursor", "is not the nextCursor of a page of this list");
            }
            if (cursor.position() >= SLICES.size()) {
                throw context.invalid("cursor", "is not the nextCursor of a page of this list");
            }
            return page(query, status, (int) cursor.position(), cursor.windowStart());
        });
    }

    /** @param pageInfo the continuation inside the slice, or null for the slice's first page */
    private Mono<Page<Order>> page(OrderQuery query, String status, int slice, String pageInfo) {
        GetOrdersRequest.Builder request = GetOrdersRequest.builder()
            .limit(ShoplineGlobalPagingLimits.limit(query.pageSize(), ShoplineGlobalPagingLimits.ORDERS));
        if (pageInfo != null) {
            request.pageInfo(pageInfo);
        } else {
            request.status(status)
                .sortCondition(NEWEST_FIRST)
                .fulfillmentStatus(SLICES.get(slice).fulfillmentStatus())
                .hiddenOrder(SLICES.get(slice).hiddenOrder())
                .createdAtMin(ShoplineGlobalValues.parameter(query.createdAfter()))
                .createdAtMax(ShoplineGlobalValues.parameter(query.createdBefore()))
                .updatedAtMin(ShoplineGlobalValues.parameter(query.updatedAfter()))
                .updatedAtMax(ShoplineGlobalValues.parameter(query.updatedBefore()));
        }
        return context.api.orderManagement().getOrdersWithResponse(request.build()).flatMap(response -> {
            List<Order> orders = new ArrayList<>();
            if (response.body() != null && response.body().getOrders() != null) {
                response.body().getOrders().forEach(order -> orders.add(ShoplineGlobalOrderMapper.order(context, order)));
            }
            String next = ShoplineGlobalLinkHeader.nextPageInfo(response);
            if (next != null) {
                return Mono.just(new Page<>(orders, new OffsetCursor(slice, next, null).encode()));
            }
            if (slice + 1 == SLICES.size()) {
                return Mono.just(new Page<>(orders, null));
            }
            // The slice has ended: the next page starts the next one, and an empty page is not handed out
            return orders.isEmpty() ? page(query, status, slice + 1, null)
                : Mono.just(new Page<>(orders, OffsetCursor.of(slice + 1).encode()));
        });
    }

    /**
     * One request: {@code POST /orders/{id}/cancel.json} with the reason, {@code restock}, {@code email}
     * (notify the customer) and {@code refund_type}. The last two are always sent: the customer gets a mail
     * only with {@code notifyCustomer = true}, and the payment goes back to the original payment method only
     * with {@code refund = true}; otherwise {@code refund_type} is {@code Manual}, with which SHOPLINE moves
     * no money. Not sent again after an HTTP 5xx; read the order to find out whether it was cancelled.
     */
    @Override
    public Mono<Order> cancel(String orderId, CancelOrder request) {
        return context.mono(Capability.ORDER_CANCEL, () -> {
            context.reportIgnored(request.scope());
            CancelOrderBody body = CancelOrderBody.builder()
                .cancelReason(request.reason())
                .restock(request.restock())
                .email(Boolean.TRUE.equals(request.notifyCustomer()))
                .refundType(Boolean.TRUE.equals(request.refund()) ? REFUND_TO_ORIGINAL_PAYMENT : NO_REFUND_BY_SHOPLINE)
                .build();
            return context.api.orderManagement().cancelOrder(CancelOrderRequest.builder().id(orderId).body(body).build())
                .map(response -> ShoplineGlobalOrderMapper.order(context, response.getOrder()));
        });
    }
}
