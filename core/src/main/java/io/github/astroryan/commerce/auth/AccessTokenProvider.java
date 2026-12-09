package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.observe.TokenEvent;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Gives every native client the access token of a store and renews it in time.
 *
 * A token that expires within {@link TokenRefresher#refreshAhead()} is refreshed before it is
 * handed out. All refreshes go through {@link TokenStore#refreshExclusively}, so two callers that
 * find the same token expiring cause one refresh. Within this provider they share one operation:
 * it is not cancelled when a caller cancels, {@link CommerceListener#onTokenRefresh} hears its
 * outcome once, and all of them get the same token or the same error.
 *
 * A refresh whose result the token store cannot save fails with kind {@code TOKEN_NOT_SAVED}: the
 * platform has rotated the pair, so the stored one may be unusable. That is another failure than a
 * refresh the platform rejected ({@code REAUTHORIZATION_REQUIRED}) or one that did not reach it.
 *
 * No background thread refreshes the tokens of idle stores. An application that must keep a
 * grant alive (a Cafe24 refresh token lasts two weeks) calls {@link #refreshNow} from its own
 * scheduler.
 */
public final class AccessTokenProvider {

    private final TokenStore tokenStore;
    private final TokenRefresher refresher;
    private final List<CommerceListener> listeners;
    private final Clock clock;
    // The refreshes that are running, each shared by every caller that arrives meanwhile
    private final Map<Refresh, Mono<StoreToken>> refreshes = new ConcurrentHashMap<>();

    public AccessTokenProvider(TokenStore tokenStore, TokenRefresher refresher, List<CommerceListener> listeners) {
        this(tokenStore, refresher, listeners, Clock.systemUTC());
    }

    public AccessTokenProvider(TokenStore tokenStore, TokenRefresher refresher, List<CommerceListener> listeners,
                               Clock clock) {
        this.tokenStore = Objects.requireNonNull(tokenStore, "tokenStore");
        this.refresher = Objects.requireNonNull(refresher, "refresher");
        this.listeners = List.copyOf(listeners);
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * The token to send now. It fails with {@link ReauthorizationRequiredException} when the store
     * has no token or the platform rejects the refresh.
     */
    public Mono<StoreToken> token(StoreRef store) {
        return load(store).flatMap(token ->
            token.expiresWithin(refresher.refreshAhead(), clock.instant()) ? refresh(store, token) : Mono.just(token));
    }

    /**
     * Replaces a token the platform has just rejected with HTTP 401.
     *
     * @param rejected the token that was sent. If the store already holds another one, that one is
     *                 returned without a refresh.
     */
    public Mono<StoreToken> refreshRejected(StoreRef store, StoreToken rejected) {
        return refresh(store, rejected);
    }

    /** Refreshes the stored token whatever its expiry, for an application that keeps a grant alive. */
    public Mono<StoreToken> refreshNow(StoreRef store) {
        return load(store).flatMap(token -> refresh(store, token));
    }

    private Mono<StoreToken> load(StoreRef store) {
        return tokenStore.load(store)
            .switchIfEmpty(Mono.error(() -> reauthorizationRequired(store, "No token is stored for " + store)));
    }

    /**
     * One refresh for all callers that found the same token of a store expiring or rejected. The
     * operation belongs to none of them: it runs to its end when the caller that started it
     * cancels, it tells the listeners its outcome once, and every caller that waits for it gets the
     * same token or the same error.
     */
    private Mono<StoreToken> refresh(StoreRef store, StoreToken seen) {
        return Mono.defer(() -> refreshes.computeIfAbsent(new Refresh(store, seen), key -> refreshOnce(store, seen)
            // Before the outcome reaches a caller, so that a caller who asks again starts a new refresh
            .doOnTerminate(() -> refreshes.remove(key))
            .cache()));
    }

    private Mono<StoreToken> refreshOnce(StoreRef store, StoreToken seen) {
        return Mono.defer(() -> {
            // What the platform answered the refresh with; null while it has not, and when the store
            // let this operation share the run of another
            AtomicReference<StoreToken> rotated = new AtomicReference<>();
            return tokenStore
                .refreshExclusively(store, seen, current -> refresher.refresh(store, current)
                    .doOnNext(rotated::set)
                    .doOnError(ReauthorizationRequiredException.class,
                        error -> notify(store, TokenEvent.Outcome.REAUTHORIZATION_REQUIRED)))
                // The platform rotated the pair and the store did not take it
                .onErrorMap(error -> rotated.get() != null, error -> {
                    notify(store, TokenEvent.Outcome.NOT_SAVED);
                    // The store's own message is not repeated here: a database error can quote the row it
                    // could not write, which is the new token pair. It stays in the cause
                    return CommerceException.builder(ErrorKind.TOKEN_NOT_SAVED, "The token of " + store
                            + " was refreshed, but the token store failed to save the new one (" + error.getClass().getName()
                            + "). The stored token may no longer work; the merchant may have to authorize the app again")
                        .store(store).cause(error).build();
                })
                // After the store accepted the new pair, so the listener hears of each stored refresh
                // once. A result the store dropped (the grant was deleted or replaced meanwhile) is none
                .doOnNext(current -> {
                    if (current.equals(rotated.get())) {
                        notify(store, TokenEvent.Outcome.REFRESHED);
                    }
                })
                .switchIfEmpty(Mono.error(() -> reauthorizationRequired(store, "The token of " + store + " was deleted")));
        });
    }

    /** The key of a running refresh: callers that saw another token of the store do not share it. */
    private record Refresh(StoreRef store, StoreToken seen) {
    }

    private void notify(StoreRef store, TokenEvent.Outcome outcome) {
        CommerceListener.each(listeners, listener -> listener.onTokenRefresh(new TokenEvent(store, outcome)));
    }

    private static CommerceException reauthorizationRequired(StoreRef store, String message) {
        return CommerceException.builder(ErrorKind.REAUTHORIZATION_REQUIRED, message).store(store).build();
    }
}
