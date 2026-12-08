package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Map;

/** The authorization code flow of a platform. One implementation per platform. */
public interface OAuthFlow {

    /** The URL the merchant is sent to. {@code state} comes back in the callback. */
    URI authorizationUrl(StoreRef store, String state);

    /**
     * Finishes the flow from the callback request: verifies what the platform sent back (its
     * signature and {@code expectedState}), exchanges the code and saves the token.
     *
     * @param callbackParameters the query parameters of the callback, as received
     */
    Mono<StoreToken> complete(StoreRef store, Map<String, String> callbackParameters, String expectedState);
}
