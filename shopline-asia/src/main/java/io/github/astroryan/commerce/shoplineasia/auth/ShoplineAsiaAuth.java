package io.github.astroryan.commerce.shoplineasia.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.CredentialState;
import io.github.astroryan.commerce.auth.OAuthFlow;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenRefresher;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.http.HttpTransport;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * The three kinds of token of SHOPLINE Asia. All are sent the same way; they differ in how they
 * are obtained.
 *
 * <ul>
 *   <li><b>Staff token</b>, made by the merchant in the admin: the application saves it itself,
 *       {@code tokenStore.save(store, StoreToken.nonExpiring(token))}. It cannot be refreshed.</li>
 *   <li><b>App OAuth token</b>: the authorization code flow of this class against the central
 *       server {@code developers.shoplineapp.com}. It lives about six months and is refreshed
 *       with its refresh token; every answer brings a new pair.</li>
 *   <li><b>App installation token</b>: SHOPLINE sends it in a webhook when a merchant installs the
 *       app. {@link #acceptInstallationToken} saves it and deletes it again on revocation.</li>
 * </ul>
 *
 * A store is its merchant ID. An app that does not know the merchant yet uses
 * {@link #authorizationUrl(String)} and {@link #complete(Map, String)}, which names the store from
 * {@code resource_owner_id} of the token answer.
 *
 * Not confirmed with a live store: whether the server returns {@code state} (the documentation
 * does not name it; it is sent, and a callback without it is refused whenever the application
 * gave an expected state, so if the server drops it the flows that pass a state fail), the status
 * and body of a rejected refresh, and whether the refresh accepts its parameters only in the query
 * string, as documented and as sent here.
 *
 * Sources (read 2026-12-09): https://shopline-developers.readme.io/docs/authorization-server-uri-params ,
 * /docs/after-user-has-authorized , /docs/refresh-token , /docs/oauth-error-code ,
 * /docs/app-installation-token .
 */
public final class ShoplineAsiaAuth implements OAuthFlow, TokenRefresher {

    private static final Logger log = LoggerFactory.getLogger(ShoplineAsiaAuth.class);

    /** Where the authorization server is, unless the entry class was given a base URL. */
    public static final String AUTHORIZATION_SERVER = "https://developers.shoplineapp.com";

    static final String AUTHORIZE_PATH = "/oauth/authorize";
    static final String TOKEN_PATH = "/oauth/token";
    /**
     * The refresh token "will expire within one day after the access token has expired", so a
     * refresh must happen while the access token is still valid. A week leaves room for a store
     * that is called rarely.
     */
    static final Duration REFRESH_AHEAD = Duration.ofDays(7);
    static final String INSTALLATION_TOKEN_CREATE = "access_token/app_installation_token_create";
    static final String INSTALLATION_TOKEN_REVOKE = "access_token/app_installation_token_revoke";

    private final ShoplineAsiaApp app;
    private final HttpTransport transport;
    private final TokenStore tokenStore;
    private final ObjectMapper mapper;
    private final String serverUrl;
    private final Clock clock;

    public ShoplineAsiaAuth(ShoplineAsiaApp app, HttpTransport transport, TokenStore tokenStore, ObjectMapper mapper,
                            String serverUrl) {
        this(app, transport, tokenStore, mapper, serverUrl, Clock.systemUTC());
    }

    ShoplineAsiaAuth(ShoplineAsiaApp app, HttpTransport transport, TokenStore tokenStore, ObjectMapper mapper,
                     String serverUrl, Clock clock) {
        this.app = app;
        this.transport = transport;
        this.tokenStore = tokenStore;
        this.mapper = mapper;
        this.serverUrl = serverUrl;
        this.clock = clock;
    }

    /** The authorization page for a merchant the app does not know yet: the user picks the store. */
    public URI authorizationUrl(String state) {
        return authorizationUrl(null, state);
    }

    /** The authorization page for this merchant ({@code merchant_id}). */
    @Override
    public URI authorizationUrl(StoreRef store, String state) {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("client_id", required(app.clientId(), "clientId"));
        query.put("response_type", "code");
        query.put("redirect_uri", required(app.redirectUri(), "redirectUri"));
        query.put("scope", String.join(" ", app.scopes().stream().sorted().toList()));
        if (store != null) {
            query.put("merchant_id", store.storeId());
        }
        if (state != null) {
            query.put("state", state);
        }
        return URI.create(serverUrl + AUTHORIZE_PATH + "?" + encode(query));
    }

    /**
     * Finishes the flow for a merchant the app did not know: exchanges the code and saves the
     * token under the merchant the token belongs to.
     *
     * <p>Nothing but the state ties this callback to the browser session that started the flow:
     * the merchant is taken from the token answer, so without it anyone could have a grant of a
     * merchant of their choosing linked to another user's session. The state is therefore required
     * here: {@code expectedState} must be the value given to {@link #authorizationUrl(String)} for
     * this session, and the callback must carry it. A callback without it is refused and nothing
     * is saved; an application whose session already knows the merchant uses
     * {@link #complete(StoreRef, Map, String)}.
     *
     * @return the store the token was saved for
     * @throws IllegalArgumentException when {@code expectedState} is null or blank
     */
    public Mono<StoreRef> complete(Map<String, String> callbackParameters, String expectedState) {
        if (expectedState == null || expectedState.isBlank()) {
            throw new IllegalArgumentException("The flow for a merchant the app does not know needs the state of the "
                + "session: without it the grant of any merchant could be linked to this session");
        }
        return exchange(callbackParameters, expectedState)
            .flatMap(answer -> {
                if (answer.merchantId() == null) {
                    return Mono.error(failure(ErrorKind.SERVER,
                        "The token answer names no merchant (resource_owner_id), so the store is unknown", null));
                }
                StoreRef store = StoreRef.of(Platform.SHOPLINE_ASIA, answer.merchantId());
                return tokenStore.save(store, answer.token()).thenReturn(store);
            });
    }

    /**
     * Fails, and saves nothing, when the token belongs to another merchant than {@code store}.
     *
     * @param expectedState the state given to {@link #authorizationUrl(StoreRef, String)}. When it is
     *                      not null, the callback must carry the same value: a callback without a state
     *                      is refused. Null only when no state was sent; the merchant of the token is
     *                      then the one check
     */
    @Override
    public Mono<StoreToken> complete(StoreRef store, Map<String, String> callbackParameters, String expectedState) {
        return exchange(callbackParameters, expectedState)
            .flatMap(answer -> {
                if (!store.storeId().equals(answer.merchantId())) {
                    return Mono.error(CommerceException.builder(ErrorKind.AUTHENTICATION,
                        "The authorization was given for merchant " + answer.merchantId() + ", not for " + store.storeId())
                        .store(store).build());
                }
                return tokenStore.save(store, answer.token()).thenReturn(answer.token());
            });
    }

    private Mono<TokenAnswer> exchange(Map<String, String> callbackParameters, String expectedState) {
        return Mono.defer(() -> {
            String error = callbackParameters.get("error");
            if (error != null) {
                return Mono.error(failure(ErrorKind.AUTHENTICATION, "The merchant's authorization failed: " + error, null));
            }
            // A state the application sent must come back, the same and not blank; a callback without it
            // is not this session's. (The documentation does not say that the server returns the state.
            // Should it not, an application can only pass null and rely on the merchant of the token.)
            String state = callbackParameters.get("state");
            boolean matches = expectedState == null ? state == null
                : state != null && !state.isBlank() && MessageDigest.isEqual(
                    state.getBytes(StandardCharsets.UTF_8), expectedState.getBytes(StandardCharsets.UTF_8));
            if (!matches) {
                return Mono.error(failure(ErrorKind.AUTHENTICATION, state == null
                    ? "The callback carries no state, and one was sent with the authorization request"
                    : "The state of the callback is not the one that was sent", null));
            }
            String code = callbackParameters.get("code");
            if (code == null || code.isBlank()) {
                return Mono.error(failure(ErrorKind.AUTHENTICATION, "The callback carries no authorization code", null));
            }
            Map<String, String> body = new LinkedHashMap<>();
            body.put("code", code);
            body.put("grant_type", "authorization_code");
            body.put("client_id", required(app.clientId(), "clientId"));
            body.put("client_secret", required(app.clientSecret(), "clientSecret"));
            body.put("redirect_uri", required(app.redirectUri(), "redirectUri"));
            byte[] json;
            try {
                json = mapper.writeValueAsBytes(body);
            } catch (IOException e) {
                return Mono.error(e);
            }
            HttpCall call = new HttpCall("POST", URI.create(serverUrl + TOKEN_PATH), Map.of(
                "Content-Type", List.of("application/json"), "Accept", List.of("application/json"),
                "User-Agent", List.of(app.userAgent())), json);
            return send(call, ErrorKind.AUTHENTICATION, null);
        });
    }

    @Override
    public Duration refreshAhead() {
        return REFRESH_AHEAD;
    }

    @Override
    public Mono<StoreToken> refresh(StoreRef store, StoreToken current) {
        return Mono.defer(() -> {
            if (current.refreshToken() == null) {
                // A staff token or an installation token that the platform rejected
                return Mono.error(failure(ErrorKind.REAUTHORIZATION_REQUIRED,
                    "The token of " + store + " has no refresh token: the merchant must issue or authorize a new one", store));
            }
            Map<String, String> query = new LinkedHashMap<>();
            query.put("grant_type", "refresh_token");
            query.put("client_id", required(app.clientId(), "clientId"));
            query.put("client_secret", required(app.clientSecret(), "clientSecret"));
            query.put("refresh_token", current.refreshToken());
            query.put("redirect_uri", required(app.redirectUri(), "redirectUri"));
            HttpCall call = new HttpCall("POST", URI.create(serverUrl + TOKEN_PATH + "?" + encode(query)), Map.of(
                "Accept", List.of("application/json"), "User-Agent", List.of(app.userAgent())), null);
            return send(call, ErrorKind.REAUTHORIZATION_REQUIRED, store).map(TokenAnswer::token);
        });
    }

    /**
     * Saves the installation token of a signed {@code access_token/app_installation_token_create}
     * webhook as the store's token, and deletes the store's token on
     * {@code access_token/app_installation_token_revoke} when it is the revoked one, so a token
     * saved meanwhile stays. Any other topic does nothing.
     *
     * <p><b>Only a delivery whose signature was checked changes a credential.</b> A delivery with
     * another assurance than {@link WebhookAssurance#SIGNED_BODY} (the unsigned delivery an
     * integration by staff token accepts for its merchant) is ignored whatever its topic: anyone
     * who knows the endpoint and the merchant ID can send one, and it could otherwise replace or
     * delete the merchant's token. SHOPLINE signs these two events, which belong to apps.
     *
     * <p><b>Events are applied in the order of their time, not of their arrival.</b> Webhooks arrive
     * in any order and more than once. The time is the one the signature covers
     * ({@link VerifiedWebhook#signedAt()}, the header {@code x-shopline-developer-event-timestamp}, in
     * seconds), and the token store keeps the time of the last event that was accepted next to the
     * token, also after the token was deleted ({@link TokenStore#updateAtomically}). The rule, in one
     * atomic step of the store:
     * <ol>
     *   <li>An event older than the last accepted one is ignored. So of two creates delivered in the
     *       wrong order the newer token stays, and a create that is delivered again after the
     *       revocation does not bring the token back.</li>
     *   <li>A newer event is applied: a create stores its token; a revocation deletes the stored token
     *       when it is the one it names (a token saved meanwhile stays) and leaves a digest of the
     *       token it names. Either becomes the last accepted event.</li>
     *   <li>An event of the <b>same second</b> as the last accepted one: a revocation is applied as
     *       in 2. A create is ignored when its token is the one the last revocation named (a create
     *       and its revocation in one second end with no token, in either order of arrival), and
     *       when a token is stored that is not smaller than its own in the order of
     *       {@link String#compareTo} (of two creates in one second the same one stays in either
     *       order; so does a create that is delivered twice). Otherwise it is applied: SHOPLINE can
     *       revoke the old token and create the new one in the same second.</li>
     * </ol>
     * What this cannot decide: three events in one second, and a create that is older than the
     * revocation of <em>another</em> token and arrives after it (it is ignored as older, and the
     * token stored before stays). A delivery whose timestamp is not a time cannot be ordered and
     * fails without a change.
     *
     * @return whether the webhook was one of the two and was applied; false for one that was ignored
     */
    public Mono<Boolean> acceptInstallationToken(VerifiedWebhook webhook) {
        boolean create = INSTALLATION_TOKEN_CREATE.equals(webhook.topic());
        if (!create && !INSTALLATION_TOKEN_REVOKE.equals(webhook.topic())) {
            return Mono.just(false);
        }
        if (webhook.platform() != Platform.SHOPLINE_ASIA || webhook.assurance() != WebhookAssurance.SIGNED_BODY
            || webhook.store() == null) {
            log.warn("Ignored a {} webhook for {} that carries no checked signature ({}): no token was changed",
                webhook.topic(), webhook.store(), webhook.assurance());
            return Mono.just(false);
        }
        JsonNode resource = webhook.json().path("resource");
        String token = resource.path("token").asText("");
        if (token.isEmpty()) {
            return Mono.error(failure(ErrorKind.AUTHENTICATION, "The " + webhook.topic() + " webhook carries no token", webhook.store()));
        }
        Instant at = webhook.signedAt().orElse(null);
        if (at == null) {
            return Mono.error(failure(ErrorKind.AUTHENTICATION, "The " + webhook.topic()
                + " webhook carries no timestamp that is a time, so it cannot be put in order with the others", webhook.store()));
        }
        // expires_in is 9999999999 seconds (the year 2340): kept as a token that does not expire
        StoreToken created = create ? new StoreToken(token, null, null, null, scopes(resource.path("scopes"))) : null;
        String digest = digest(token);
        // Set by the last run of the update: the store may run it more than once
        AtomicBoolean applied = new AtomicBoolean();
        return tokenStore.updateAtomically(webhook.store(), state -> {
            applied.set(false);
            Instant last = state.lastEventAt();
            if (last != null && at.isBefore(last)) {
                return state;
            }
            boolean sameSecond = at.equals(last);
            if (created == null) {
                // Only the token the event names; another one stays
                StoreToken stored = state.token();
                applied.set(true);
                return new CredentialState(stored != null && stored.accessToken().equals(token) ? null : stored, at, digest);
            }
            if (digest.equals(state.revokedTokenDigest())) {
                // The token the last revocation named does not come back: no create of it can be newer
                return state;
            }
            if (sameSecond && state.token() != null && state.token().accessToken().compareTo(token) >= 0) {
                return state;
            }
            applied.set(true);
            return new CredentialState(created, at, state.revokedTokenDigest());
        }).map(state -> {
            if (!applied.get()) {
                log.info("Ignored a {} webhook for {} dated {}: an event that is not older was applied before",
                    webhook.topic(), webhook.store(), at);
            }
            return applied.get();
        });
    }

    /** The hexadecimal SHA-256 of a token: what the store keeps of a revoked one. */
    private static String digest(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private record TokenAnswer(StoreToken token, String merchantId) {
    }

    /**
     * @param rejected the kind of a failure the server states itself (HTTP 400 or 401, the codes of
     *                 RFC 6749 such as {@code invalid_grant}); any other failure keeps the kind of its status
     */
    private Mono<TokenAnswer> send(HttpCall call, ErrorKind rejected, StoreRef store) {
        return transport.exchange(call)
            .onErrorMap(error -> !(error instanceof CommerceException), error -> CommerceException
                .builder(ErrorKind.TRANSPORT, "No response from " + call.uri().getHost() + ": " + error)
                .store(store).platform(Platform.SHOPLINE_ASIA).cause(error).build())
            .map(result -> {
                JsonNode body = read(result);
                if (!result.isSuccess()) {
                    boolean stated = result.status() == 400 || result.status() == 401;
                    String code = body.path("error").asText(null);
                    String description = body.path("error_description").asText(null);
                    throw CommerceException
                        .builder(stated ? rejected : ErrorKind.ofHttpStatus(result.status()),
                            "The token request was answered with HTTP " + result.status()
                                + (code != null ? " " + code : "") + (description != null ? ": " + description : ""))
                        .store(store).platform(Platform.SHOPLINE_ASIA)
                        .httpStatus(result.status()).platformCode(code).rawBody(result.bodyText()).build();
                }
                String accessToken = body.path("access_token").asText("");
                if (accessToken.isEmpty()) {
                    throw CommerceException.builder(ErrorKind.SERVER, "The token answer has no access_token")
                        .store(store).platform(Platform.SHOPLINE_ASIA).httpStatus(result.status()).build();
                }
                Instant expires = body.path("expires_in").canConvertToLong()
                    ? issuedAt(body).plusSeconds(body.get("expires_in").asLong()) : null;
                String refreshToken = body.path("refresh_token").asText(null);
                // The refresh token has no stated end of its own: it is surely valid as long as the access token
                StoreToken token = new StoreToken(accessToken, expires, refreshToken, refreshToken != null ? expires : null,
                    scopes(body.path("scope")));
                return new TokenAnswer(token, body.path("resource_owner_id").asText(null));
            });
    }

    /** {@code created_at} in seconds when the answer has it, otherwise now. */
    private Instant issuedAt(JsonNode body) {
        return body.path("created_at").canConvertToLong() ? Instant.ofEpochSecond(body.get("created_at").asLong()) : clock.instant();
    }

    private JsonNode read(HttpResult result) {
        try {
            JsonNode body = mapper.readTree(result.body());
            return body != null ? body : mapper.missingNode();
        } catch (IOException e) {
            return mapper.missingNode();
        }
    }

    /** Scopes are one string, separated by spaces. */
    private static Set<String> scopes(JsonNode value) {
        return value.isTextual() && !value.asText().isBlank()
            ? new LinkedHashSet<>(List.of(value.asText().trim().split("\\s+"))) : Set.of();
    }

    private static CommerceException failure(ErrorKind kind, String message, StoreRef store) {
        return CommerceException.builder(kind, message).store(store).platform(Platform.SHOPLINE_ASIA).build();
    }

    private static String required(String value, String name) {
        if (value == null || value.isBlank()) {
            throw new IllegalStateException("ShoplineAsiaApp." + name + " is needed for the OAuth flow");
        }
        return value;
    }

    private static String encode(Map<String, String> query) {
        StringJoiner joined = new StringJoiner("&");
        query.forEach((name, value) -> joined.add(name + "=" + URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20")));
        return joined.toString();
    }
}
