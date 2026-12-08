package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

import java.util.function.Function;

/**
 * Where the tokens of the stores are kept. {@link InMemoryTokenStore} is the only implementation
 * the SDK ships; an application that runs more than one instance must supply its own over its
 * database, holding a lock per store during {@link #refreshExclusively}.
 */
public interface TokenStore {

    /** The token of the store, or empty when none is stored. */
    Mono<StoreToken> load(StoreRef store);

    Mono<Void> save(StoreRef store, StoreToken token);

    Mono<Void> delete(StoreRef store);

    /**
     * Runs {@code refresher} for this store at most once at a time, across all users of the store.
     *
     * Inside the exclusive section the implementation reads the stored token again. If it is no
     * longer equal to {@code seen}, another caller has refreshed it: that token is returned and
     * {@code refresher} is not called. Otherwise {@code refresher} is called with the stored
     * token, and its result is saved before the exclusive section ends and before it is returned.
     * A platform that rotates refresh tokens rejects the second use of an old one, so two
     * refreshes of the same token would cost the store its grant.
     *
     * @param seen the token the caller found to be expiring or rejected
     * @return the token to use now; empty when the store has no token any more; the failure of
     *         {@code refresher}, after which the stored token is unchanged
     */
    Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen,
                                        Function<StoreToken, Mono<StoreToken>> refresher);
}
