package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.paging.Pages;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/** Orders are read and cancelled here; creating one is left to the native client. */
public interface OrderOperations {

    /** Empty when the order does not exist. */
    Mono<Order> get(String orderId);

    Mono<Page<Order>> list(OrderQuery query);

    /** Every order from the query's cursor on; pages are fetched as the subscriber asks for more. */
    default Flux<Order> listAll(OrderQuery query) {
        return Pages.all(query.cursor(), cursor -> list(query.withCursor(cursor)));
    }

    /**
     * Cancels the order and returns it. Whether the payment is refunded depends on the platform:
     * {@code capabilities().describe(Capability.ORDER_CANCEL)} names the limit.
     */
    Mono<Order> cancel(String orderId, CancelOrder request);
}
