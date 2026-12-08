package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Every operation takes the product ID as well, because two platforms cannot address a variant
 * without it.
 */
public interface VariantOperations {

    /** All variants of the product; at least one. */
    Flux<Variant> list(String productId);

    /** Empty when the product or the variant does not exist. */
    Mono<Variant> get(String productId, String variantId);

    Mono<Variant> create(String productId, CreateVariant request);

    Mono<Variant> update(String productId, String variantId, UpdateVariant request);

    Mono<Void> delete(String productId, String variantId);
}
