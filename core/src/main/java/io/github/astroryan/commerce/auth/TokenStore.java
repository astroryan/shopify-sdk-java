package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

import java.util.function.Function;

/**
 * Where the tokens of the stores are kept. {@link InMemoryTokenStore} is the only implementation
 * the SDK ships; an application that runs more than one instance must supply its own over its
 * database, holding a lock per store during {@link #refreshExclusively}.
 *
 * <p><b>The contract of a shared store.</b> Three things change a store's token: a new authorization
 * ({@link #save}), an uninstall or a revocation ({@link #delete}, {@link #deleteIfUnchanged}) and a
 * refresh ({@link #refreshExclusively}). The first two can happen while a refresh is on its way to
 * the platform, and they win: the result of a refresh replaces only the token the refresh started
 * from, and a deletion on behalf of a token removes only that token. Over a database both are one
 * conditional statement ({@code UPDATE .. WHERE access_token = :seen}, {@code DELETE .. WHERE
 * access_token = :expected}) or a row lock held from the read to the write; a read followed by an
 * unconditional write is not enough.
 */
public interface TokenStore {

    /** The token of the store, or empty when none is stored. */
    Mono<StoreToken> load(StoreRef store);

    /** Stores the token of a new authorization, replacing whatever is stored. */
    Mono<Void> save(StoreRef store, StoreToken token);

    /** Deletes the store's token, whatever it is: the store was uninstalled or is to be forgotten. */
    Mono<Void> delete(StoreRef store);

    /**
     * Deletes the store's token only if it still equals {@code expected}, as one atomic step
     * (compare-and-delete). For a revocation that names a token: a token the store received
     * meanwhile stays.
     *
     * @return whether a token was deleted
     */
    Mono<Boolean> deleteIfUnchanged(StoreRef store, StoreToken expected);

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
     * <p>The result is saved <b>only in place of the token the refresher was called with</b>. When
     * that token was deleted or replaced while the refresher ran (an uninstall, a new
     * authorization), the result is dropped, nothing is written, and what is stored now is
     * returned: a deleted grant is not brought back and a newer one is not overwritten.
     *
     * <p>When saving the result fails, the returned {@code Mono} fails with that error. The
     * platform has rotated the pair by then, so the stored one may no longer work;
     * {@link AccessTokenProvider} reports that case as kind {@code TOKEN_NOT_SAVED}.
     *
     * @param seen the token the caller found to be expiring or rejected
     * @return the token to use now: the refresher's result when it was saved, otherwise what is
     *         stored; empty when the store has no token any more; the failure of
     *         {@code refresher}, after which the stored token is unchanged
     */
    Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen,
                                        Function<StoreToken, Mono<StoreToken>> refresher);
}
