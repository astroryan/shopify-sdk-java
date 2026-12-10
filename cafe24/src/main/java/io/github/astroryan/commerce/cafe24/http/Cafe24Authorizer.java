package io.github.astroryan.commerce.cafe24.http;

import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.RequestAuthorizer;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * Adds what every Cafe24 request carries: the API version, {@code Content-Type: application/json}
 * (Cafe24 answers 400 without it, also to a GET) and the credentials of the API.
 */
public final class Cafe24Authorizer implements RequestAuthorizer {

    /**
     * The API version the generated clients were built from. Without the header Cafe24 applies the
     * version configured for the app in the Developer Center, and silently the oldest live version
     * once that one has expired.
     */
    public static final String API_VERSION = "2026-09-01";
    public static final String VERSION_HEADER = "X-Cafe24-Api-Version";

    private final String credentialHeader;
    private final String credential;

    private Cafe24Authorizer(String credentialHeader, String credential) {
        this.credentialHeader = credentialHeader;
        this.credential = credential;
    }

    /** Admin API: {@code Authorization: Bearer} with the mall's access token. */
    public static Cafe24Authorizer admin() {
        return new Cafe24Authorizer(null, null);
    }

    /**
     * Front API: HTTP Basic with the client ID and the Front API key. Without a key the client ID
     * alone is sent in {@code X-Cafe24-Client-Id}, which Cafe24 treats as unauthenticated.
     */
    public static Cafe24Authorizer front(Cafe24App app) {
        if (app.frontApiKey() == null) {
            return new Cafe24Authorizer("X-Cafe24-Client-Id", app.clientId());
        }
        String pair = app.clientId() + ":" + app.frontApiKey();
        return new Cafe24Authorizer("Authorization",
            "Basic " + Base64.getEncoder().encodeToString(pair.getBytes(StandardCharsets.UTF_8)));
    }

    /** Customer API: the fixed headers only; each call carries the shopper's own token. */
    public static Cafe24Authorizer customer() {
        return new Cafe24Authorizer(null, null);
    }

    @Override
    public HttpCall authorize(HttpCall call, StoreToken token) {
        HttpCall result = call.withHeader(VERSION_HEADER, API_VERSION).withHeader("Content-Type", "application/json");
        if (token != null) {
            return result.withHeader("Authorization", "Bearer " + token.accessToken());
        }
        return credentialHeader != null ? result.withHeader(credentialHeader, credential) : result;
    }
}
