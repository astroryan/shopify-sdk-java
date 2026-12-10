package io.github.astroryan.commerce.shopify.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.OAuthFlow;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenRefresher;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.http.HttpTransport;
import io.github.astroryan.commerce.shopify.ShopifyApp;
import io.github.astroryan.commerce.shopify.http.ShopifyUrls;
import reactor.core.publisher.Mono;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Collectors;

/**
 * How an app gets and renews the Admin API token of a store. All four grants post to
 * {@code /admin/oauth/access_token} of the store:
 * <ul>
 *   <li>the authorization code flow ({@link #authorizationUrl}, {@link #complete});</li>
 *   <li>token exchange for an embedded app ({@link #exchangeSessionToken});</li>
 *   <li>client credentials for the stores of the app's own organisation ({@link #clientCredentials});</li>
 *   <li>the refresh of an expiring offline token ({@link #refresh}), which the SDK runs by itself.</li>
 * </ul>
 * The first two always ask for an expiring offline token ({@code expiring=1}): Shopify rejects
 * non-expiring offline tokens of public apps from 2027-04-01. A non-expiring token that a custom app
 * already has is saved as {@code StoreToken.nonExpiring(..)} and never refreshed.
 */
public final class ShopifyAuth implements OAuthFlow, TokenRefresher {

    static final String TOKEN_EXCHANGE = "urn:ietf:params:oauth:grant-type:token-exchange";
    static final String ID_TOKEN = "urn:ietf:params:oauth:token-type:id_token";
    static final String OFFLINE_ACCESS_TOKEN = "urn:shopify:params:oauth:token-type:offline-access-token";
    /** An access token lives one hour; it is renewed this long before it expires. */
    static final Duration REFRESH_AHEAD = Duration.ofMinutes(5);
    /** The statuses with which the token endpoint refuses a grant; documented: 401 {@code invalid_request} for a refresh token. */
    static final Set<Integer> REFUSED_STATUSES = Set.of(400, 401, 403);

    private final ShopifyApp app;
    private final ShopifyUrls urls;
    private final HttpTransport transport;
    private final ObjectMapper mapper;
    private final TokenStore tokenStore;
    private final Clock clock;

    public ShopifyAuth(ShopifyApp app, ShopifyUrls urls, HttpTransport transport, ObjectMapper mapper, TokenStore tokenStore) {
        this(app, urls, transport, mapper, tokenStore, Clock.systemUTC());
    }

    /** @param clock the moment a token response is counted from; a test passes a clock that stands still */
    public ShopifyAuth(ShopifyApp app, ShopifyUrls urls, HttpTransport transport, ObjectMapper mapper, TokenStore tokenStore, Clock clock) {
        this.app = app;
        this.urls = urls;
        this.transport = transport;
        this.mapper = mapper;
        this.tokenStore = tokenStore;
        this.clock = clock;
    }

    @Override
    public URI authorizationUrl(StoreRef store, String state) {
        if (app.redirectUri() == null) {
            throw new IllegalStateException("The authorization code flow needs ShopifyApp.redirectUri");
        }
        Map<String, String> query = new LinkedHashMap<>();
        query.put("client_id", app.clientId());
        query.put("scope", String.join(",", app.scopes()));
        query.put("redirect_uri", app.redirectUri().toString());
        query.put("state", state);
        return URI.create(urls.authorize(store) + "?" + form(query));
    }

    /**
     * Checks the callback (the {@code hmac} over the other parameters, {@code state}, {@code shop}),
     * exchanges the code for an expiring offline token and saves it. A callback with a part missing
     * is refused before any request, also one without a code or without parameters at all.
     */
    @Override
    public Mono<StoreToken> complete(StoreRef store, Map<String, String> callbackParameters, String expectedState) {
        return Mono.defer(() -> {
            if (callbackParameters == null || !validHmac(callbackParameters)) {
                return Mono.error(refused(store, "The hmac of the authorization callback is missing or does not match"));
            }
            if (expectedState == null || !expectedState.equals(callbackParameters.get("state"))) {
                return Mono.error(refused(store, "The state of the authorization callback is not the one that was sent"));
            }
            if (!store.storeId().equals(callbackParameters.get("shop"))) {
                return Mono.error(refused(store, "The authorization callback is for another shop"));
            }
            String code = callbackParameters.get("code");
            if (code == null || code.isBlank()) {
                return Mono.error(refused(store, "The authorization callback carries no code"));
            }
            Map<String, String> form = credentials();
            form.put("code", code);
            form.put("expiring", "1");
            return requestToken(store, form, ErrorKind.AUTHENTICATION).flatMap(token -> save(store, token));
        });
    }

    /**
     * Token exchange: turns the session token (ID token) that App Bridge gives an embedded app into an
     * expiring offline token of the store, and saves it. Shopify validates the session token.
     */
    public Mono<StoreToken> exchangeSessionToken(StoreRef store, String sessionToken) {
        return Mono.defer(() -> {
            Map<String, String> form = credentials();
            form.put("grant_type", TOKEN_EXCHANGE);
            form.put("subject_token", sessionToken);
            form.put("subject_token_type", ID_TOKEN);
            form.put("requested_token_type", OFFLINE_ACCESS_TOKEN);
            form.put("expiring", "1");
            return requestToken(store, form, ErrorKind.AUTHENTICATION).flatMap(token -> save(store, token));
        });
    }

    /**
     * The client credentials grant: a token that lives 24 hours and has no refresh token. Shopify
     * allows it only when the app and the store belong to the same organisation. With
     * {@code ShopifyApp.clientCredentials} the SDK asks again by itself when the token expires.
     */
    public Mono<StoreToken> clientCredentials(StoreRef store) {
        return Mono.defer(() -> requestClientCredentials(store)).flatMap(token -> save(store, token));
    }

    @Override
    public Duration refreshAhead() {
        return REFRESH_AHEAD;
    }

    /**
     * Renews the token: with its refresh token, which Shopify replaces on every refresh, or for an app
     * of the client credentials grant by asking again. Any other token cannot be renewed.
     */
    @Override
    public Mono<StoreToken> refresh(StoreRef store, StoreToken current) {
        return Mono.defer(() -> {
            if (current.refreshToken() != null) {
                Map<String, String> form = credentials();
                form.put("grant_type", "refresh_token");
                form.put("refresh_token", current.refreshToken());
                return requestToken(store, form, ErrorKind.REAUTHORIZATION_REQUIRED);
            }
            if (app.clientCredentials()) {
                return requestClientCredentials(store);
            }
            return Mono.error(CommerceException.builder(ErrorKind.REAUTHORIZATION_REQUIRED,
                "The token of " + store + " has no refresh token: the merchant must authorize the app again").store(store).build());
        });
    }

    private Mono<StoreToken> requestClientCredentials(StoreRef store) {
        Map<String, String> form = credentials();
        form.put("grant_type", "client_credentials");
        return requestToken(store, form, ErrorKind.REAUTHORIZATION_REQUIRED);
    }

    private Map<String, String> credentials() {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("client_id", app.clientId());
        form.put("client_secret", app.clientSecret());
        return form;
    }

    /**
     * @param rejected the kind of the failure when Shopify answers with a 4xx status: the grant was refused
     */
    private Mono<StoreToken> requestToken(StoreRef store, Map<String, String> form, ErrorKind rejected) {
        Map<String, List<String>> headers = Map.of(
            "Content-Type", List.of("application/x-www-form-urlencoded"), "Accept", List.of("application/json"));
        HttpCall call = new HttpCall("POST", urls.accessToken(store), headers, form(form).getBytes(StandardCharsets.UTF_8));
        return transport.exchange(call)
            .onErrorMap(error -> !(error instanceof CommerceException), error -> CommerceException
                .builder(ErrorKind.TRANSPORT, "No response from the token endpoint of " + store + ": " + error).store(store).cause(error).build())
            .map(result -> read(store, result, rejected));
    }

    private StoreToken read(StoreRef store, HttpResult result, ErrorKind rejected) {
        JsonNode body;
        try {
            body = result.body().length == 0 ? mapper.createObjectNode() : mapper.readTree(result.body());
        } catch (IOException e) {
            body = mapper.createObjectNode();
        }
        String accessToken = body.path("access_token").asText(null);
        if (!result.isSuccess() || accessToken == null) {
            // 400, 401, 403: Shopify refused the grant. Anything else: the outcome is unknown and a stored token stays
            ErrorKind kind = REFUSED_STATUSES.contains(result.status()) ? rejected
                : result.isSuccess() ? ErrorKind.SERVER : ErrorKind.ofHttpStatus(result.status());
            String error = body.path("error").asText(null);
            return failure(store, kind, "The token endpoint answered with HTTP " + result.status()
                + (error == null ? "" : " (" + error + ")"), result, error);
        }
        Instant now = clock.instant();
        Set<String> scopes = new LinkedHashSet<>();
        for (String scope : body.path("scope").asText("").split(",")) {
            if (!scope.isBlank()) {
                scopes.add(scope.trim());
            }
        }
        return new StoreToken(accessToken,
            body.has("expires_in") ? now.plusSeconds(body.path("expires_in").asLong()) : null,
            body.path("refresh_token").asText(null),
            body.has("refresh_token_expires_in") ? now.plusSeconds(body.path("refresh_token_expires_in").asLong()) : null,
            scopes);
    }

    private static StoreToken failure(StoreRef store, ErrorKind kind, String message, HttpResult result, String code) {
        // the body is not kept: a token endpoint may echo credentials
        throw CommerceException.builder(kind, message).store(store).httpStatus(result.status()).platformCode(code).build();
    }

    private Mono<StoreToken> save(StoreRef store, StoreToken token) {
        return tokenStore.save(store, token).thenReturn(token);
    }

    // hmac = hex HMAC-SHA256, keyed with the client secret, of the other parameters sorted by name as key=value&...
    private boolean validHmac(Map<String, String> parameters) {
        String received = parameters.get("hmac");
        if (received == null) {
            return false;
        }
        String message = new TreeMap<>(parameters).entrySet().stream()
            .filter(parameter -> !parameter.getKey().equals("hmac"))
            .map(parameter -> parameter.getKey() + "=" + parameter.getValue())
            .collect(Collectors.joining("&"));
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(app.clientSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
                received.toLowerCase().getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static CommerceException refused(StoreRef store, String message) {
        return CommerceException.builder(ErrorKind.AUTHENTICATION, message).store(store).build();
    }

    private static String form(Map<String, String> values) {
        return values.entrySet().stream()
            .map(value -> URLEncoder.encode(value.getKey(), StandardCharsets.UTF_8) + "="
                + URLEncoder.encode(String.valueOf(value.getValue()), StandardCharsets.UTF_8))
            .collect(Collectors.joining("&"));
    }
}
