package io.github.astroryan.commerce.shoplineglobal.auth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.OAuthFlow;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenRefresher;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobalApp;
import io.github.astroryan.commerce.shoplineglobal.http.ShoplineGlobalErrorDecoder;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;

/**
 * SHOPLINE global's app authorization (the page "App authorization"): the install request, the
 * authorization URL, the callback, and the token create and refresh calls. It is OAuth's authorization code
 * flow with SHOPLINE's own details: camelCase parameters, {@code customField} in place of {@code state},
 * signed requests, and a refresh that needs no refresh token.
 */
public final class ShoplineGlobalAuth implements OAuthFlow, TokenRefresher {

    /**
     * How long before expiry a token is refreshed. A token lives 10 hours and the page warns not to
     * refresh right after creating one; the old token stays valid for 5 minutes after a refresh.
     */
    static final Duration REFRESH_AHEAD = Duration.ofMinutes(30);

    /** The documented lifetime, used when a token response has no readable {@code expireTime}. */
    static final Duration TOKEN_LIFETIME = Duration.ofHours(10);

    /** A signed request from SHOPLINE is refused when its timestamp is further than this from now. */
    static final Duration TIMESTAMP_WINDOW = Duration.ofMinutes(10);

    private final ShoplineGlobalApp app;
    private final CommerceRuntime runtime;
    private final Function<StoreRef, String> baseUrl;
    private final ShoplineGlobalSigner signer;
    private final Clock clock;

    /**
     * @param baseUrl the URL of a store that the documented paths are appended to
     *                ({@code https://{handle}.myshopline.com})
     */
    public ShoplineGlobalAuth(ShoplineGlobalApp app, CommerceRuntime runtime, Function<StoreRef, String> baseUrl) {
        this(app, runtime, baseUrl, Clock.systemUTC());
    }

    /**
     * @param clock the time a token request is signed with and a signed request of SHOPLINE is checked against;
     *              a test passes a clock that stands still
     */
    public ShoplineGlobalAuth(ShoplineGlobalApp app, CommerceRuntime runtime, Function<StoreRef, String> baseUrl, Clock clock) {
        this.app = Objects.requireNonNull(app, "app");
        this.runtime = Objects.requireNonNull(runtime, "runtime");
        this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl");
        this.signer = new ShoplineGlobalSigner(app.appSecret());
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    /**
     * Step 1: verifies the request SHOPLINE sends to the app URL when a merchant installs or opens the app
     * ({@code appkey}, {@code handle}, {@code timestamp}, {@code sign}, and {@code lang} for an embedded app).
     *
     * @param query the query parameters, decoded
     * @return the store the request is for
     * @throws CommerceException of kind {@code AUTHENTICATION} when the request is not SHOPLINE's
     */
    public StoreRef verifyInstallRequest(Map<String, String> query) {
        verifySigned(query, null);
        return StoreRef.of(Platform.SHOPLINE_GLOBAL, query.get("handle"));
    }

    /**
     * Step 2: the authorization page of the store.
     *
     * @param state sent as {@code customField}, which SHOPLINE passes back in the callback; null for none
     */
    @Override
    public URI authorizationUrl(StoreRef store, String state) {
        if (app.redirectUri() == null) {
            throw new IllegalStateException("ShoplineGlobalApp has no redirectUri");
        }
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("appKey", app.appKey());
        parameters.put("responseType", "code");
        parameters.put("scope", String.join(",", app.scopes()));
        parameters.put("redirectUri", app.redirectUri());
        if (state != null) {
            parameters.put("customField", state);
        }
        StringBuilder url = new StringBuilder(baseUrl.apply(store)).append("/admin/oauth-web/#/oauth/authorize");
        char separator = '?';
        for (Map.Entry<String, String> parameter : parameters.entrySet()) {
            url.append(separator).append(parameter.getKey()).append('=')
                .append(URLEncoder.encode(parameter.getValue(), StandardCharsets.UTF_8).replace("+", "%20"));
            separator = '&';
        }
        return URI.create(url.toString());
    }

    /**
     * Steps 3 to 5: verifies the callback ({@code sign}, the 10-minute timestamp window, the app key, the
     * store and {@code customField}), exchanges {@code code} for a token and saves it.
     */
    @Override
    public Mono<StoreToken> complete(StoreRef store, Map<String, String> callbackParameters, String expectedState) {
        return Mono.defer(() -> {
            verifySigned(callbackParameters, store);
            if (expectedState != null && !expectedState.equals(callbackParameters.get("customField"))) {
                throw rejected(store, "customField is not the state that was sent");
            }
            String code = callbackParameters.get("code");
            if (code == null || code.isBlank()) {
                throw rejected(store, "the callback has no code");
            }
            String body;
            try {
                body = runtime.mapper().writeValueAsString(Map.of("code", code));
            } catch (JsonProcessingException e) {
                throw new IllegalStateException(e);
            }
            return tokenCall(store, "/admin/oauth/token/create", body)
                .flatMap(token -> runtime.tokenStore().save(store, token).thenReturn(token));
        });
    }

    @Override
    public Duration refreshAhead() {
        return REFRESH_AHEAD;
    }

    /**
     * Step 6: the signed refresh call. The app key and the signature are the credential; there is no
     * refresh token. A token without an expiry is a private app's, which is renewed by hand in the
     * SHOPLINE Admin.
     */
    @Override
    public Mono<StoreToken> refresh(StoreRef store, StoreToken current) {
        if (current.accessExpiresAt() == null) {
            return Mono.error(() -> CommerceException.builder(ErrorKind.REAUTHORIZATION_REQUIRED,
                "The token of " + store + " does not expire and cannot be refreshed: a private app's token is"
                    + " renewed in the SHOPLINE Admin").store(store).build());
        }
        return tokenCall(store, "/admin/oauth/token/refresh", null);
    }

    /** A POST signed over body + timestamp, with the headers {@code appkey}, {@code timestamp} and {@code sign}. */
    private Mono<StoreToken> tokenCall(StoreRef store, String path, String body) {
        return Mono.defer(() -> {
            String timestamp = String.valueOf(clock.millis());
            Map<String, List<String>> headers = new LinkedHashMap<>();
            headers.put("Content-Type", List.of("application/json"));
            headers.put("Accept", List.of("application/json"));
            headers.put("appkey", List.of(app.appKey()));
            headers.put("timestamp", List.of(timestamp));
            headers.put("sign", List.of(signer.signBody(body != null ? body : "", timestamp)));
            HttpCall call = new HttpCall("POST", URI.create(baseUrl.apply(store) + path), headers,
                body != null ? body.getBytes(StandardCharsets.UTF_8) : null);
            return runtime.transport().exchange(call)
                .onErrorMap(error -> !(error instanceof CommerceException), error -> CommerceException
                    .builder(ErrorKind.TRANSPORT, "No response from " + call.uri().getHost() + ": " + error)
                    .store(store).cause(error).build())
                .map(result -> readToken(store, result));
        });
    }

    private StoreToken readToken(StoreRef store, HttpResult result) {
        ObjectMapper mapper = runtime.mapper();
        JsonNode envelope;
        try {
            envelope = mapper.readTree(result.body());
        } catch (IOException e) {
            envelope = null;
        }
        if (envelope == null) {
            envelope = mapper.missingNode();
        }
        JsonNode data = envelope.path("data");
        String accessToken = data.path("accessToken").asText(null);
        if (envelope.path("code").asInt() != 200 || accessToken == null) {
            throw ShoplineGlobalErrorDecoder.tokenFailure(store, result, envelope);
        }
        String scope = data.path("scope").asText("");
        return new StoreToken(accessToken, expiry(data.path("expireTime").asText(null)), null, null,
            scope.isBlank() ? Set.of() : new HashSet<>(List.of(scope.trim().split("\\s*,\\s*"))));
    }

    // "2023-11-10T16:37:48.178+00:00"
    private Instant expiry(String expireTime) {
        try {
            return OffsetDateTime.parse(expireTime).toInstant();
        } catch (DateTimeParseException | NullPointerException e) {
            return clock.instant().plus(TOKEN_LIFETIME);
        }
    }

    /**
     * What the install request and the callback share: the signature over the sorted parameters, a
     * timestamp inside the window, this app's key and, when given, the expected store.
     */
    private void verifySigned(Map<String, String> parameters, StoreRef expectedStore) {
        if (!signer.verifyQuery(parameters)) {
            throw rejected(expectedStore, "the signature does not match");
        }
        long timestamp;
        try {
            timestamp = Long.parseLong(parameters.getOrDefault("timestamp", ""));
        } catch (NumberFormatException e) {
            throw rejected(expectedStore, "the timestamp is missing or not a number");
        }
        if (Duration.between(Instant.ofEpochMilli(timestamp), clock.instant()).abs().compareTo(TIMESTAMP_WINDOW) > 0) {
            throw rejected(expectedStore, "the timestamp is more than " + TIMESTAMP_WINDOW.toMinutes() + " minutes from now");
        }
        if (!app.appKey().equals(parameters.get("appkey"))) {
            throw rejected(expectedStore, "the app key is not this app's");
        }
        String handle = parameters.get("handle");
        if (handle == null || handle.isBlank() || (expectedStore != null && !expectedStore.storeId().equals(handle))) {
            throw rejected(expectedStore, "the handle is missing or not the expected store's");
        }
    }

    private static CommerceException rejected(StoreRef store, String reason) {
        return CommerceException.builder(ErrorKind.AUTHENTICATION, "The request is not accepted as SHOPLINE's: " + reason)
            .platform(Platform.SHOPLINE_GLOBAL).store(store).build();
    }
}
