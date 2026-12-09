package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

import java.util.function.Function;
import java.util.function.UnaryOperator;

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
 *
 * <p><b>The event mark.</b> Besides the token a store keeps, per store, a time and a digest
 * ({@link CredentialState}): the mark by which credential events that a platform dates are put in
 * order ({@link #updateAtomically}). It is a companion entry of the token, not a part of it:
 * <ul>
 *   <li>it is read and written only by {@link #updateAtomically}, in the same atomic step as the
 *       token;</li>
 *   <li>{@link #save}, {@link #delete}, {@link #deleteIfUnchanged} and {@link #refreshExclusively}
 *       leave it as it is. In particular <b>deleting the token does not delete the mark</b>: over a
 *       database it is a row or columns of their own that outlive the token;</li>
 *   <li>it is kept without a time limit. It is one timestamp and one digest per store, and it is
 *       replaced by the next event that is accepted. The platform that needs it (SHOPLINE Asia) does
 *       not say for how long it delivers an event again, so no age is known after which an old
 *       event can no longer arrive; a mark that was removed lets a repeated old "create" event
 *       restore a credential that was revoked. An application that must forget a merchant
 *       altogether removes the mark itself, knowing that.</li>
 * </ul>
 * A store that is used for Shopify, SHOPLINE global and Cafe24 only is never asked for a mark, but
 * must still implement the method.
 *
 * <p>An implementation that lets several callers share one run of {@link #refreshExclusively} gives
 * all of them the same result or the same error.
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
     * Replaces the store's token and its event mark together, as one atomic step: reads both,
     * calls {@code update} with them, and writes what it returns: the token (stored, replaced, or
     * deleted when the result has none) and the mark. Nothing else may change the store's token or
     * mark between the read and the write. When {@code update} returns the state it was given,
     * nothing is written.
     *
     * <p>Over a database this is one transaction that locks the store's rows ({@code SELECT .. FOR
     * UPDATE} on the token and the mark, or the lock {@link #refreshExclusively} holds), or an
     * optimistic write that is conditional on the values read and starts again when it loses. For
     * that reason {@code update} is a pure function of its argument and <b>may be called more than
     * once</b>; only the result of its last call is written.
     *
     * <p>This is how events are applied that the platform dates and delivers in any order: the
     * function compares the event's time with {@link CredentialState#lastEventAt()} and returns the
     * state unchanged for an event that is older.
     *
     * @return the state after the step: what {@code update} returned last
     */
    Mono<CredentialState> updateAtomically(StoreRef store, UnaryOperator<CredentialState> update);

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
