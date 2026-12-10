package io.github.astroryan.commerce.cafe24.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.OAuthFlow;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenRefresher;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.cafe24.http.Cafe24Urls;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.HttpTransport;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Cafe24's OAuth 2.0 for the Admin API: the authorization code flow, the refresh, and the check of
 * the request with which Cafe24 opens the app from the mall admin.
 *
 * <p>An access token lives two hours and a refresh token two weeks. <b>Every refresh returns a new
 * refresh token and revokes the old one.</b> The SDK therefore refreshes only inside
 * {@link TokenStore#refreshExclusively}, which stores the new pair before anyone uses it. Two
 * things still cost a mall its grant, and the merchant must then authorize again
 * ({@code ReauthorizationRequiredException}): a refresh whose response is lost on the way, and a
 * mall whose token is not refreshed for two weeks. An application with more than one instance
 * needs its own {@link TokenStore} with a lock per mall; the in-memory store is safe within one
 * process only.
 */
public final class Cafe24Auth implements OAuthFlow, TokenRefresher {

    /** A refresh starts this long before the access token expires. */
    private static final Duration REFRESH_AHEAD = Duration.ofMinutes(5);

    private final Cafe24App app;
    private final Cafe24Urls urls;
    private final TokenStore tokenStore;
    private final Cafe24TokenEndpoint tokenEndpoint;

    public Cafe24Auth(Cafe24App app, Cafe24Urls urls, HttpTransport transport, ObjectMapper mapper,
                      TokenStore tokenStore, Clock clock) {
        this.app = app;
        this.urls = urls;
        this.tokenStore = tokenStore;
        this.tokenEndpoint = new Cafe24TokenEndpoint(app, urls, transport, mapper, clock);
    }

    /**
     * The URL on the mall's own host that the merchant is sent to. The scopes of the app are sent
     * with the prefix {@code mall.}, separated by spaces.
     */
    @Override
    public URI authorizationUrl(StoreRef store, String state) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("response_type", "code");
        query.put("client_id", app.clientId());
        query.put("state", state);
        query.put("redirect_uri", redirectUri());
        query.put("scope", app.scopes().stream()
            .map(scope -> scope.startsWith("mall.") ? scope : "mall." + scope)
            .collect(Collectors.joining(" ")));
        return URI.create(urls.oauth(store, "authorize") + "?" + Cafe24TokenEndpoint.form(query));
    }

    /**
     * Checks {@code state}, exchanges the code (valid for one minute, once) and saves the token of
     * the mall. Cafe24 signs nothing in the callback; {@code state} is the only check.
     */
    @Override
    public Mono<StoreToken> complete(StoreRef store, Map<String, String> callbackParameters, String expectedState) {
        return Mono.defer(() -> {
            String error = callbackParameters.get("error");
            if (error != null) {
                return Mono.error(CommerceException
                    .builder(ErrorKind.AUTHENTICATION, "Cafe24 refused the authorization of " + store + ": " + error
                        + ", " + callbackParameters.getOrDefault("error_description", ""))
                    .store(store).platformCode(error).requestId(callbackParameters.get("trace_id")).build());
            }
            String state = callbackParameters.get("state");
            if (expectedState == null || state == null || !sameText(state, expectedState)) {
                return Mono.error(failure(store, "The state of the authorization callback is not the one that was sent"));
            }
            String code = callbackParameters.get("code");
            if (code == null || code.isBlank()) {
                return Mono.error(failure(store, "The authorization callback has no code"));
            }
            Map<String, String> grant = new LinkedHashMap<>();
            grant.put("grant_type", "authorization_code");
            grant.put("code", code);
            grant.put("redirect_uri", redirectUri());
            return tokenEndpoint.request(store, grant)
                .flatMap(token -> tokenStore.save(store, token).thenReturn(token));
        });
    }

    @Override
    public Duration refreshAhead() {
        return REFRESH_AHEAD;
    }

    /** One use of the refresh token; the caller saves the new pair. Never call it outside the token store's exclusive section. */
    @Override
    public Mono<StoreToken> refresh(StoreRef store, StoreToken current) {
        if (current.refreshToken() == null) {
            return Mono.error(CommerceException
                .builder(ErrorKind.REAUTHORIZATION_REQUIRED, "The token of " + store + " has no refresh token")
                .store(store).build());
        }
        Map<String, String> grant = new LinkedHashMap<>();
        grant.put("grant_type", "refresh_token");
        grant.put("refresh_token", current.refreshToken());
        return tokenEndpoint.request(store, grant);
    }

    /**
     * Verifies the request with which Cafe24 opens the app from the mall admin and names the mall.
     * This is how an app learns the mall ID before the authorization flow.
     *
     * @param query the query parameters of the request, decoded, with {@code hmac}
     * @throws CommerceException of kind {@code AUTHENTICATION} when the signature is missing or wrong
     */
    public StoreRef verifyAppLaunch(Map<String, String> query) {
        String sent = query.get(Cafe24AppLaunch.SIGNATURE_PARAMETER);
        String mallId = query.get("mall_id");
        if (sent == null || mallId == null || !sameText(sent, Cafe24AppLaunch.signature(app.clientSecret(), query))) {
            throw CommerceException.builder(ErrorKind.AUTHENTICATION, "The app launch request is not signed by Cafe24")
                .platform(Platform.CAFE24).build();
        }
        return StoreRef.of(Platform.CAFE24, mallId);
    }

    private String redirectUri() {
        if (app.redirectUri() == null) {
            throw new IllegalStateException("Cafe24App.redirectUri is needed for the authorization flow");
        }
        return app.redirectUri();
    }

    private static boolean sameText(String a, String b) {
        return MessageDigest.isEqual(a.getBytes(StandardCharsets.UTF_8), b.getBytes(StandardCharsets.UTF_8));
    }

    private static CommerceException failure(StoreRef store, String message) {
        return CommerceException.builder(ErrorKind.AUTHENTICATION, message).store(store).build();
    }
}
