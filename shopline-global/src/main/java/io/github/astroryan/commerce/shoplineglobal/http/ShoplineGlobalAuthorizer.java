package io.github.astroryan.commerce.shoplineglobal.http;

import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.RequestAuthorizer;

/** Admin REST and Admin GraphQL take the store's access token as a bearer token; data calls are not signed. */
public final class ShoplineGlobalAuthorizer implements RequestAuthorizer {

    @Override
    public HttpCall authorize(HttpCall call, StoreToken token) {
        return call.withHeader("Authorization", "Bearer " + token.accessToken());
    }
}
