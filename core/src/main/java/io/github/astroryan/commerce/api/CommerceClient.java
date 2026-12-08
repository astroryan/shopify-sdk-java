package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.api.standin.StoreRef;

/**
 * The unified API of one store; the same type on every platform.
 *
 * <p>Rules that hold for every operation, on every platform:
 * <ul>
 *   <li>An operation the platform does not support returns a {@code Mono} or {@code Flux} that fails
 *       with {@code UnsupportedCapabilityException}; nothing is sent. {@link #capabilities()} tells
 *       beforehand.</li>
 *   <li>A filter the platform cannot apply on its server fails the same way, and the message names
 *       the filter. An adapter never filters on the client and never ignores a filter.</li>
 *   <li>{@code get} completes empty when the resource does not exist; every other operation fails
 *       with a {@code CommerceException} of kind {@code NOT_FOUND}.</li>
 *   <li>A request is validated before anything is sent: a missing required extension or extension
 *       field, or a common field the platform cannot take, fails with {@code ValidationException}
 *       and a field error. An extension of another platform is ignored and reported to the
 *       listener.</li>
 *   <li>On an update, a field that is not set is left unchanged.</li>
 *   <li>Identifiers are the platform's own, unchanged, so they can be passed to the native client.</li>
 * </ul>
 */
public interface CommerceClient {

    StoreRef store();

    Capabilities capabilities();

    ProductOperations products();

    VariantOperations variants();

    InventoryOperations inventory();

    OrderOperations orders();

    FulfillmentOperations fulfillments();

    CustomerOperations customers();

    WebhookSubscriptionOperations webhooks();

    StoreOperations storeInfo();

    /**
     * The native client of this store.
     *
     * @throws IllegalArgumentException when the platform has no such type; the message names the types it has
     */
    <N> N unwrap(Class<N> nativeClientType);
}
