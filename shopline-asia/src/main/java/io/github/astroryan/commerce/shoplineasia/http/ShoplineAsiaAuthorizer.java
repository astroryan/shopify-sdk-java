package io.github.astroryan.commerce.shoplineasia.http;

import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.RequestAuthorizer;

import java.util.Objects;

/**
 * Adds what every SHOPLINE Asia Open API request carries: {@code Authorization: Bearer} with the
 * store's token (a staff token, an OAuth token and an installation token are sent the same way)
 * and the {@code User-Agent} header, which the platform calls mandatory.
 *
 * Not confirmed with a live store: what the platform answers without a {@code User-Agent}.
 *
 * Source: https://open-api.docs.shoplineapp.com/docs/openapi-request-example (read 2026-12-09).
 */
public final class ShoplineAsiaAuthorizer implements RequestAuthorizer {

    private final String userAgent;

    /** @param userAgent the value the platform asks for: the handle of the calling app or shop */
    public ShoplineAsiaAuthorizer(String userAgent) {
        this.userAgent = Objects.requireNonNull(userAgent, "userAgent");
    }

    @Override
    public HttpCall authorize(HttpCall call, StoreToken token) {
        return call.withHeader("Authorization", "Bearer " + token.accessToken())
            .withHeader("User-Agent", userAgent);
    }
}
