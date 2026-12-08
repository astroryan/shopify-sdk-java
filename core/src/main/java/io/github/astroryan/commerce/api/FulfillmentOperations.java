package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.UpdateTracking;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface FulfillmentOperations {

    /** The fulfillments of one order; empty when nothing was shipped. */
    Flux<Fulfillment> list(String orderId);

    Mono<Fulfillment> create(String orderId, CreateFulfillment request);

    Mono<Fulfillment> updateTracking(String orderId, String fulfillmentId, UpdateTracking request);
}
