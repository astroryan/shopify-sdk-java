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
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Gives every native client the access token of a store and renews it in time.
 *
 * A token that expires within {@link TokenRefresher#refreshAhead()} is refreshed before it is
 * handed out. All refreshes go through {@link TokenStore#refreshExclusively}, so two callers that
 * find the same token expiring cause one refresh.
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

    private Mono<StoreToken> refresh(StoreRef store, StoreToken seen) {
        return Mono.defer(() -> {
            // What the platform answered this caller's refresh with; null while it has not, and for
            // a caller that shares another one's refresh
            AtomicReference<StoreToken> rotated = new AtomicReference<>();
            return tokenStore
                .refreshExclusively(store, seen, current -> refresher.refresh(store, current)
                    .doOnNext(rotated::set)
                    .doOnError(ReauthorizationRequiredException.class,
                        error -> notify(store, TokenEvent.Outcome.REAUTHORIZATION_REQUIRED)))
                // The platform rotated the pair and the store did not take it
                .onErrorMap(error -> rotated.get() != null, error -> {
                    notify(store, TokenEvent.Outcome.NOT_SAVED);
                    return CommerceException.builder(ErrorKind.TOKEN_NOT_SAVED, "The token of " + store
                            + " was refreshed, but the token store failed to save the new one: " + error
                            + ". The stored token may no longer work; the merchant may have to authorize the app again")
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

    private void notify(StoreRef store, TokenEvent.Outcome outcome) {
        CommerceListener.each(listeners, listener -> listener.onTokenRefresh(new TokenEvent(store, outcome)));
    }

    private static CommerceException reauthorizationRequired(StoreRef store, String message) {
        return CommerceException.builder(ErrorKind.REAUTHORIZATION_REQUIRED, message).store(store).build();
    }
}
