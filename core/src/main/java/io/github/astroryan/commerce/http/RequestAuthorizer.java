package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.auth.StoreToken;

/** Adds the platform's credentials and fixed headers to a call. */
public interface RequestAuthorizer {

    /**
     * @param token the store's current token; null when the executor has no token provider and
     *              the authorizer holds the credentials itself
     * @return the call to send
     */
    HttpCall authorize(HttpCall call, StoreToken token);
}
