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

    /**
     * One page of the orders that match the query. Without a filter it is every order of the store,
     * newest first by the time of creation where the platform can sort;
     * {@code capabilities().describe(Capability.ORDER_LIST)} says where it cannot.
     */
    Mono<Page<Order>> list(OrderQuery query);

    /** Every order from the query's cursor on; pages are fetched as the subscriber asks for more. */
    default Flux<Order> listAll(OrderQuery query) {
        return Pages.all(query.cursor(), cursor -> list(query.withCursor(cursor)));
    }

    /**
     * Cancels the order and returns it. The payment is refunded only when the request asks for it
     * ({@link CancelOrder#refund()}), and the customer is told only when it asks for that;
     * {@code capabilities().describe(Capability.ORDER_CANCEL)} names what a platform cannot do.
     */
    Mono<Order> cancel(String orderId, CancelOrder request);
}
