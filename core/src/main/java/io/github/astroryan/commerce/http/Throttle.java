package io.github.astroryan.commerce.http;

import reactor.core.publisher.Mono;

/**
 * The client-side rate limit of one store. {@link ApiCallExecutor} keeps one instance per store,
 * so a busy store never delays another.
 */
public interface Throttle {

    /** Lets every call through at once. */
    Throttle NONE = call -> Mono.empty();

    /**
     * Completes when the call may be sent. It fails with {@code RateLimitedException} when the
     * permit cannot be given in time.
     */
    Mono<Void> acquire(HttpCall call);

    /** Corrects the throttle from what the platform reports in a response. */
    default void update(HttpResult result) {
    }
}
