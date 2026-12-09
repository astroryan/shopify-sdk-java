package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Keeps tokens in memory. Tokens are lost when the process ends, and the exclusive refresh holds
 * within this one process only: use it for one application instance, or for tests.
 */
public class InMemoryTokenStore implements TokenStore {

    private final Map<StoreRef, StoreToken> tokens = new ConcurrentHashMap<>();
    // The refresh that is running for a store; every caller that arrives meanwhile shares its result
    private final Map<StoreRef, Mono<StoreToken>> refreshes = new ConcurrentHashMap<>();

    @Override
    public Mono<StoreToken> load(StoreRef store) {
        return Mono.fromSupplier(() -> tokens.get(store));
    }

    @Override
    public Mono<Void> save(StoreRef store, StoreToken token) {
        return Mono.fromRunnable(() -> tokens.put(store, token));
    }

    @Override
    public Mono<Void> delete(StoreRef store) {
        return Mono.fromRunnable(() -> tokens.remove(store));
    }

    @Override
    public Mono<Boolean> deleteIfUnchanged(StoreRef store, StoreToken expected) {
        return Mono.fromSupplier(() -> expected != null && tokens.remove(store, expected));
    }

    @Override
    public Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen,
                                               Function<StoreToken, Mono<StoreToken>> refresher) {
        return Mono.defer(() -> refreshes.computeIfAbsent(store, key -> Mono
            .defer(() -> {
                StoreToken stored = tokens.get(key);
                if (stored == null || !Objects.equals(stored, seen)) {
                    // Refreshed (or deleted) by another caller since this one looked
                    return Mono.justOrEmpty(stored);
                }
                // Only in place of the token the refresh started from: a grant that was deleted or
                // replaced while the platform answered is not brought back or overwritten
                return refresher.apply(stored).flatMap(fresh ->
                    tokens.replace(key, stored, fresh) ? Mono.just(fresh) : Mono.justOrEmpty(tokens.get(key)));
            })
            .doFinally(signal -> refreshes.remove(key))
            // One run for all subscribers, and it finishes even when the first caller cancels
            .cache()));
    }
}
