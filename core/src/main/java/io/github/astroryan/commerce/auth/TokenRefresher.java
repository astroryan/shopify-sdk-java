package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

import java.time.Duration;

/** Renews the token of a store at the platform. One implementation per platform. */
public interface TokenRefresher {

    /** How long before the access token expires a refresh starts. */
    Duration refreshAhead();

    /**
     * Asks the platform for a new token. The caller saves it.
     *
     * @return the new token. It fails with {@code ReauthorizationRequiredException} when the
     *         platform rejects the refresh or the token cannot be refreshed at all, and with any
     *         other {@code CommerceException} when the outcome is unknown (the token then stays).
     */
    Mono<StoreToken> refresh(StoreRef store, StoreToken current);
}
