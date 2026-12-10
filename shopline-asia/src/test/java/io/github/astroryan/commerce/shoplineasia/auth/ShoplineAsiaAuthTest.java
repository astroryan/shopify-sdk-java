package io.github.astroryan.commerce.shoplineasia.auth;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.shoplineasia.webhook.ShoplineAsiaWebhookVerifier;
import io.github.astroryan.commerce.testing.LocalServers;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The OAuth flow, the refresh and the installation tokens against a local mock server. The token
 * answers are the examples of https://shopline-developers.readme.io/docs/after-user-has-authorized
 * and /docs/app-installation-token (docs, 2026-12-09) with shortened tokens.
 */
class ShoplineAsiaAuthTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final String MERCHANT = "5f0bda5e4e5fca0010c81fef";
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, MERCHANT);
    private static final String TOKEN_ANSWER = """
        {"access_token": "access-1", "token_type": "Bearer", "expires_in": 15778476, "refresh_token": "refresh-1",
         "scope": "products orders", "created_at": 1678956849, "resource_owner_id": "5f0bda5e4e5fca0010c81fef"}""";

    private final ShoplineAsiaApp app = ShoplineAsiaApp.builder("sdk-test").clientId("client-1").clientSecret("secret-1")
        .scopes("orders", "products").redirectUri("https://app.example.com/oauth_callback").build();
    private MockWebServer server;
    private CommerceRuntime runtime;
    private ShoplineAsiaAuth auth;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        runtime = CommerceRuntime.builder().build();
        auth = new ShoplineAsiaAuth(app, runtime.transport(), runtime.tokenStore(), runtime.mapper(),
            "http://127.0.0.1:" + server.getPort());
    }

    @AfterEach
    void tearDown() throws IOException {
        runtime.close();
        server.shutdown();
    }

    private static MockResponse json(int status, String body) {
        return new MockResponse().setResponseCode(status).setBody(body).addHeader("Content-Type", "application/json");
    }

    @Test
    @DisplayName("Should build the authorization URL of the central server with scopes separated by spaces")
    void buildsTheAuthorizationUrl() {
        ShoplineAsiaAuth production = new ShoplineAsiaAuth(app, runtime.transport(), runtime.tokenStore(), runtime.mapper(),
            ShoplineAsiaAuth.AUTHORIZATION_SERVER);

        URI forMerchant = production.authorizationUrl(STORE, "state-1");
        URI forAnyMerchant = production.authorizationUrl("state-1");

        assertThat(forMerchant.toString()).isEqualTo("https://developers.shoplineapp.com/oauth/authorize?client_id=client-1"
            + "&response_type=code&redirect_uri=https%3A%2F%2Fapp.example.com%2Foauth_callback&scope=orders%20products"
            + "&merchant_id=5f0bda5e4e5fca0010c81fef&state=state-1");
        assertThat(forAnyMerchant.getRawQuery()).doesNotContain("merchant_id").endsWith("&state=state-1");
    }

    @Test
    @DisplayName("Should exchange the code with a JSON body and save the token with its expiry, refresh token and scopes")
    void exchangesTheCode() throws Exception {
        server.enqueue(json(200, TOKEN_ANSWER));

        StepVerifier.create(auth.complete(STORE, Map.of("code", "code-1", "state", "state-1"), "state-1"))
            .assertNext(token -> assertThat(token.accessToken()).isEqualTo("access-1"))
            .expectComplete().verify(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/oauth/token");
        assertThat(request.getHeader("Content-Type")).startsWith("application/json");
        JsonNode body = CommerceJson.mapper().readTree(request.getBody().readUtf8());
        assertThat(body.path("code").asText()).isEqualTo("code-1");
        assertThat(body.path("grant_type").asText()).isEqualTo("authorization_code");
        assertThat(body.path("client_id").asText()).isEqualTo("client-1");
        assertThat(body.path("client_secret").asText()).isEqualTo("secret-1");
        assertThat(body.path("redirect_uri").asText()).isEqualTo("https://app.example.com/oauth_callback");

        StoreToken saved = runtime.tokenStore().load(STORE).block();
        assertThat(saved.accessToken()).isEqualTo("access-1");
        assertThat(saved.refreshToken()).isEqualTo("refresh-1");
        // created_at + expires_in
        assertThat(saved.accessExpiresAt()).isEqualTo(Instant.ofEpochSecond(1678956849L + 15778476L));
        assertThat(saved.scopes()).containsExactlyInAnyOrder("products", "orders");
    }

    // Corrected by the review of 2026-12-09: this test completed the flow with a callback that carried no
    // state although one was expected, and so linked a grant to a session that nothing tied it to
    @Test
    @DisplayName("Should name the store from resource_owner_id when the merchant was not known before and the state is the session's")
    void namesTheStoreFromTheTokenAnswer() {
        server.enqueue(json(200, TOKEN_ANSWER));

        StepVerifier.create(auth.complete(Map.of("code", "code-1", "state", "state-1"), "state-1"))
            .expectNext(STORE).expectComplete().verify(TIMEOUT);

        assertThat(runtime.tokenStore().load(STORE).block().accessToken()).isEqualTo("access-1");
    }

    @Test
    @DisplayName("Should refuse a callback without the expected state, exchange no code and save no grant")
    void refusesACallbackThatIsNotCorrelatedWithTheSession() {
        // What an attacker sends to a victim's callback URL: a code for a merchant of their own, and no state
        for (Map<String, String> callback : java.util.List.of(
                Map.of("code", "attackers-code"),
                Map.of("code", "attackers-code", "state", ""),
                Map.of("code", "attackers-code", "state", "  "),
                Map.of("code", "attackers-code", "state", "state-2"))) {
            StepVerifier.create(auth.complete(callback, "state-1"))
                .expectErrorSatisfies(error -> assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.AUTHENTICATION))
                .verify(TIMEOUT);
            StepVerifier.create(auth.complete(STORE, callback, "state-1"))
                .expectErrorSatisfies(error -> assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.AUTHENTICATION))
                .verify(TIMEOUT);
        }
        // Without the state of a session there is no flow for an unknown merchant at all
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> auth.complete(Map.of("code", "attackers-code"), null))
            .isInstanceOf(IllegalArgumentException.class);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> auth.complete(Map.of("code", "attackers-code"), " "))
            .isInstanceOf(IllegalArgumentException.class);

        assertThat(server.getRequestCount()).as("token requests").isZero();
        assertThat(runtime.tokenStore().load(STORE).block()).isNull();
    }

    @Test
    @DisplayName("Should refuse a callback with another state, without a code or for another merchant, and save nothing")
    void refusesAWrongCallback() {
        StoreRef other = StoreRef.of(Platform.SHOPLINE_ASIA, "000000000000000000000000");
        server.enqueue(json(200, TOKEN_ANSWER));

        StepVerifier.create(auth.complete(STORE, Map.of("code", "code-1", "state", "forged"), "state-1"))
            .expectErrorSatisfies(error -> assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.AUTHENTICATION))
            .verify(TIMEOUT);
        StepVerifier.create(auth.complete(STORE, Map.of("error", "access_denied"), "state-1"))
            .expectErrorSatisfies(error -> assertThat(error).hasMessageContaining("access_denied")).verify(TIMEOUT);
        assertThat(server.getRequestCount()).isZero();

        StepVerifier.create(auth.complete(other, Map.of("code", "code-1", "state", "state-1"), "state-1"))
            .expectErrorSatisfies(error -> assertThat(error).hasMessageContaining(MERCHANT)).verify(TIMEOUT);
        assertThat(runtime.tokenStore().load(other).block()).isNull();
        assertThat(runtime.tokenStore().load(STORE).block()).isNull();
    }

    @Test
    @DisplayName("Should fail the exchange with the server's code when the authorization code is rejected")
    void reportsARejectedCode() {
        server.enqueue(json(401, "{\"error\":\"invalid_grant\",\"error_description\":\"The provided authorization grant is invalid\"}"));

        StepVerifier.create(auth.complete(STORE, Map.of("code", "used"), null))
            .expectErrorSatisfies(error -> {
                CommerceException failure = (CommerceException) error;
                assertThat(failure.kind()).isEqualTo(ErrorKind.AUTHENTICATION);
                assertThat(failure.platformCode()).isEqualTo("invalid_grant");
                assertThat(failure.httpStatus()).isEqualTo(401);
            }).verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should refresh with the documented query parameters and return the new pair without saving it")
    void refreshesWithTheRefreshToken() throws Exception {
        server.enqueue(json(200, TOKEN_ANSWER.replace("access-1", "access-2").replace("refresh-1", "refresh-2")));
        StoreToken current = new StoreToken("access-1", Instant.now().plusSeconds(60), "refresh-1", null, Set.of("orders"));

        StepVerifier.create(auth.refresh(STORE, current))
            .assertNext(token -> {
                assertThat(token.accessToken()).isEqualTo("access-2");
                assertThat(token.refreshToken()).isEqualTo("refresh-2");
                assertThat(token.accessExpiresAt()).isNotNull();
            })
            .expectComplete().verify(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/oauth/token?grant_type=refresh_token&client_id=client-1&client_secret=secret-1"
            + "&refresh_token=refresh-1&redirect_uri=https%3A%2F%2Fapp.example.com%2Foauth_callback");
        assertThat(request.getBodySize()).isZero();
        // The caller saves it, inside the exclusive section of the token store
        assertThat(runtime.tokenStore().load(STORE).block()).isNull();
        assertThat(auth.refreshAhead()).isGreaterThan(Duration.ofDays(1));
    }

    @Test
    @DisplayName("Should ask for reauthorization when the refresh is rejected or the token has no refresh token, and not otherwise")
    void tellsARejectedRefreshFromAnUnknownOutcome() {
        StoreToken oauth = new StoreToken("access-1", Instant.now(), "refresh-1", null, Set.of());
        server.enqueue(json(401, "{\"error\":\"invalid_grant\"}"));
        server.enqueue(json(400, "{\"error\":\"invalid_request\"}"));
        server.enqueue(json(503, "<html>unavailable</html>"));

        for (int i = 0; i < 2; i++) {
            StepVerifier.create(auth.refresh(STORE, oauth))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(ReauthorizationRequiredException.class);
                    assertThat(((CommerceException) error).store()).isEqualTo(STORE);
                }).verify(TIMEOUT);
        }
        // The outcome is unknown: the token stays and the merchant is not asked again
        StepVerifier.create(auth.refresh(STORE, oauth))
            .expectErrorSatisfies(error -> assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.SERVER))
            .verify(TIMEOUT);

        // A staff token: nothing is sent
        StepVerifier.create(auth.refresh(STORE, StoreToken.nonExpiring("staff-token")))
            .expectError(ReauthorizationRequiredException.class).verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    private static String installationBody(String topic, String token) {
        return "{\"event\":\"AccessToken\",\"is_devstore\":true,\"merchant_id\":\"" + MERCHANT + "\",\"resource\":{"
            + "\"_id\":\"645120c39b5a04000df887cc\",\"application_id\":\"642e3aed696d9f000e94c99c\",\"expires_in\":9999999999,"
            + "\"is_app_installation_token\":true,\"scopes\":\"products orders pages addon_products\",\"token\":\"" + token + "\"},"
            + "\"topic\":\"" + topic + "\",\"trace_id\":\"79021955-9239-4435-a6bc-62dc2a685eca\",\"ts\":\"1683038404039389949\"}";
    }

    /** The delivery as SHOPLINE signs it for an app: the signature of the canonical body in the query. */
    private VerifiedWebhook installationWebhook(String topic, String token) {
        return installationWebhook(topic, token, "1683038404");
    }

    /** @param timestamp the header the signature covers: the time SHOPLINE gives the event */
    private VerifiedWebhook installationWebhook(String topic, String token, String timestamp) {
        String body = installationBody(topic, token);
        ShoplineAsiaWebhookVerifier verifier = new ShoplineAsiaWebhookVerifier(app, CommerceJson.mapper());
        // The verifier refuses the body if this is not the signature of its canonical form
        String signature = hmacSha256Hex(app.clientSecret(), timestamp + ":" + SortedJson.canonical(body));
        return verifier.verify(new WebhookRequest(body.getBytes(StandardCharsets.UTF_8),
            Map.of("x-shopline-developer-event-timestamp", java.util.List.of(timestamp)), Map.of("sign", signature)));
    }

    /** The same event as an integration by staff token receives it when it accepts unsigned deliveries: forgeable by anyone. */
    private VerifiedWebhook unsignedInstallationWebhook(String topic, String token) {
        return new ShoplineAsiaWebhookVerifier(ShoplineAsiaApp.builder("sdk-test").clientSecret("secret-1")
            .unsignedWebhookMerchantId(MERCHANT).build(), CommerceJson.mapper())
            .verify(new WebhookRequest(installationBody(topic, token).getBytes(StandardCharsets.UTF_8), Map.of(), Map.of()));
    }

    private static String hmacSha256Hex(String secret, String message) {
        try {
            javax.crypto.Mac mac = javax.crypto.Mac.getInstance("HmacSHA256");
            mac.init(new javax.crypto.spec.SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return java.util.HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The canonical form of the bodies of this test, written out by a mapper that sorts keys: they hold strings, booleans and one integer. */
    private static final class SortedJson {
        static String canonical(String body) {
            try {
                com.fasterxml.jackson.databind.ObjectMapper sorting = new com.fasterxml.jackson.databind.ObjectMapper()
                    .configure(com.fasterxml.jackson.databind.SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS, true);
                return sorting.writeValueAsString(sorting.readValue(body, java.util.TreeMap.class));
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
        }
    }

    // Corrected by the review of 2026-12-09: this test fed the credential handler deliveries that the
    // verifier had let pass without a signature, and expected it to save and delete tokens for them
    @Test
    @DisplayName("Should save a signed installation token as a token that does not expire, and delete it when it is revoked")
    void keepsInstallationTokens() {
        StepVerifier.create(auth.acceptInstallationToken(installationWebhook("access_token/app_installation_token_create", "install-1")))
            .expectNext(true).expectComplete().verify(TIMEOUT);

        StoreToken saved = runtime.tokenStore().load(STORE).block();
        assertThat(saved.accessToken()).isEqualTo("install-1");
        assertThat(saved.accessExpiresAt()).isNull();
        assertThat(saved.refreshToken()).isNull();
        assertThat(saved.scopes()).containsExactlyInAnyOrder("products", "orders", "pages", "addon_products");

        // The revocation of another token leaves the stored one
        StepVerifier.create(auth.acceptInstallationToken(installationWebhook("access_token/app_installation_token_revoke", "older")))
            .expectNext(true).expectComplete().verify(TIMEOUT);
        assertThat(runtime.tokenStore().load(STORE).block()).isNotNull();

        StepVerifier.create(auth.acceptInstallationToken(installationWebhook("access_token/app_installation_token_revoke", "install-1")))
            .expectNext(true).expectComplete().verify(TIMEOUT);
        assertThat(runtime.tokenStore().load(STORE).block()).isNull();

        StepVerifier.create(auth.acceptInstallationToken(installationWebhook("order/create", "x")))
            .expectNext(false).expectComplete().verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should change no stored token for an unsigned token event: a forged one neither replaces nor deletes the merchant's token")
    void anUnsignedTokenEventChangesNothing() {
        StoreToken merchants = StoreToken.nonExpiring("the-merchants-token");
        runtime.tokenStore().save(STORE, merchants).block();

        // A forged creation event would put the sender's token in place of the merchant's
        VerifiedWebhook forgedCreate = unsignedInstallationWebhook("access_token/app_installation_token_create", "attackers-token");
        assertThat(forgedCreate.assurance()).isEqualTo(io.github.astroryan.commerce.webhook.WebhookAssurance.UNSIGNED);
        StepVerifier.create(auth.acceptInstallationToken(forgedCreate)).expectNext(false).expectComplete().verify(TIMEOUT);
        assertThat(runtime.tokenStore().load(STORE).block()).isEqualTo(merchants);

        // A forged revocation that names the stored token would disable the integration
        StepVerifier.create(auth.acceptInstallationToken(
                unsignedInstallationWebhook("access_token/app_installation_token_revoke", "the-merchants-token")))
            .expectNext(false).expectComplete().verify(TIMEOUT);
        assertThat(runtime.tokenStore().load(STORE).block()).isEqualTo(merchants);

        // And nothing is created for a merchant without a token
        runtime.tokenStore().delete(STORE).block();
        StepVerifier.create(auth.acceptInstallationToken(forgedCreate)).expectNext(false).expectComplete().verify(TIMEOUT);
        assertThat(runtime.tokenStore().load(STORE).block()).isNull();
    }

    // Corrected by the re-review of 2026-12-10: the handler no longer reads and then deletes, it changes the
    // token and the event mark in one atomic step of the store. The race this test made (a save between the
    // read and the delete) is now a store that runs the step a second time because its first write lost
    @Test
    @DisplayName("Should delete on revocation only the token the event names: one saved while the event was handled stays")
    void aRevocationDeletesOnlyTheTokenItNames() {
        StoreToken revoked = StoreToken.nonExpiring("install-1");
        StoreToken newer = StoreToken.nonExpiring("install-2");
        // A store over a database with optimistic writes: the new installation's token arrives between its
        // read and its write, so it reads again and runs the update a second time
        java.util.concurrent.atomic.AtomicInteger runs = new java.util.concurrent.atomic.AtomicInteger();
        io.github.astroryan.commerce.auth.InMemoryTokenStore racing = new io.github.astroryan.commerce.auth.InMemoryTokenStore() {
            @Override
            public reactor.core.publisher.Mono<io.github.astroryan.commerce.auth.CredentialState> updateAtomically(
                StoreRef store, java.util.function.UnaryOperator<io.github.astroryan.commerce.auth.CredentialState> update) {
                return super.updateAtomically(store, state -> {
                    runs.incrementAndGet();
                    return state;
                }).doOnNext(update::apply).then(save(store, newer)).then(super.updateAtomically(store, update));
            }
        };
        racing.save(STORE, revoked).block();
        ShoplineAsiaAuth racingAuth = new ShoplineAsiaAuth(app, runtime.transport(), racing, runtime.mapper(),
            "http://127.0.0.1:" + server.getPort());

        StepVerifier.create(racingAuth.acceptInstallationToken(installationWebhook("access_token/app_installation_token_revoke", "install-1")))
            .expectNext(true).expectComplete().verify(TIMEOUT);

        assertThat(runs).hasValue(1);
        assertThat(racing.load(STORE).block()).as("the token that replaced the revoked one").isEqualTo(newer);
    }

    private static final String CREATE = "access_token/app_installation_token_create";
    private static final String REVOKE = "access_token/app_installation_token_revoke";

    private boolean accept(String topic, String token, String timestamp) {
        return Boolean.TRUE.equals(auth.acceptInstallationToken(installationWebhook(topic, token, timestamp)).block(TIMEOUT));
    }

    private String storedToken() {
        StoreToken stored = runtime.tokenStore().load(STORE).block();
        return stored == null ? null : stored.accessToken();
    }

    // Re-review of 2026-12-10: two signed creates delivered in the wrong order left the older token
    @Test
    @DisplayName("Should keep the newer of two installation tokens when their events arrive in the wrong order")
    void anOlderCreateDoesNotReplaceANewerOne() {
        // A was created at 100 and B at 200; B is delivered first
        assertThat(accept(CREATE, "install-B", "1683038500")).isTrue();
        assertThat(accept(CREATE, "install-A", "1683038400")).isFalse();
        assertThat(storedToken()).isEqualTo("install-B");

        // In the order of their times both are applied
        assertThat(accept(CREATE, "install-C", "1683038600")).isTrue();
        assertThat(storedToken()).isEqualTo("install-C");
        // A revocation older than the stored token's event changes nothing either
        assertThat(accept(REVOKE, "install-C", "1683038550")).isFalse();
        assertThat(storedToken()).isEqualTo("install-C");
    }

    @Test
    @DisplayName("Should not bring a revoked token back when its create event is delivered again")
    void aRepeatedCreateAfterTheRevocationRestoresNothing() {
        assertThat(accept(CREATE, "install-1", "1683038400")).isTrue();
        assertThat(accept(REVOKE, "install-1", "1683038500")).isTrue();
        assertThat(storedToken()).isNull();

        // The same create again, as SHOPLINE sends an event it believes was not received
        assertThat(accept(CREATE, "install-1", "1683038400")).isFalse();
        assertThat(storedToken()).isNull();

        // Also when the revocation arrives before the create it revokes was ever seen
        runtime.tokenStore().updateAtomically(STORE, state -> io.github.astroryan.commerce.auth.CredentialState.EMPTY).block();
        assertThat(accept(REVOKE, "install-2", "1683038700")).isTrue();
        assertThat(accept(CREATE, "install-2", "1683038600")).isFalse();
        assertThat(storedToken()).isNull();
        // The mark stays when the application deletes the token itself, and a new installation is accepted
        runtime.tokenStore().delete(STORE).block();
        assertThat(accept(CREATE, "install-2", "1683038600")).isFalse();
        assertThat(accept(CREATE, "install-3", "1683038800")).isTrue();
        assertThat(storedToken()).isEqualTo("install-3");
    }

    @Test
    @DisplayName("Should decide two events of the same second the same way in either order of arrival")
    void eventsOfTheSameSecondAreDecidedByARule() {
        String second = "1683038400";
        Runnable reset = () -> runtime.tokenStore().updateAtomically(STORE,
            state -> io.github.astroryan.commerce.auth.CredentialState.EMPTY).block();

        // Two creates: the token that is greater as a string stays
        accept(CREATE, "install-A", second);
        accept(CREATE, "install-B", second);
        assertThat(storedToken()).isEqualTo("install-B");
        reset.run();
        accept(CREATE, "install-B", second);
        assertThat(accept(CREATE, "install-A", second)).isFalse();
        assertThat(storedToken()).isEqualTo("install-B");
        // The same create twice is applied once
        assertThat(accept(CREATE, "install-B", second)).isFalse();

        // A create and its revocation: no token
        reset.run();
        accept(CREATE, "install-A", second);
        assertThat(accept(REVOKE, "install-A", second)).isTrue();
        assertThat(storedToken()).isNull();
        reset.run();
        accept(REVOKE, "install-A", second);
        assertThat(accept(CREATE, "install-A", second)).isFalse();
        assertThat(storedToken()).isNull();

        // The old token revoked and the new one created in one second, as on a new installation: the new one
        for (boolean revocationFirst : new boolean[] {true, false}) {
            reset.run();
            accept(CREATE, "install-old", "1683038300");
            if (revocationFirst) {
                accept(REVOKE, "install-old", second);
                assertThat(accept(CREATE, "install-new", second)).isTrue();
            } else {
                assertThat(accept(CREATE, "install-new", second)).isTrue();
                accept(REVOKE, "install-old", second);
            }
            assertThat(storedToken()).as("revocation first: %s", revocationFirst).isEqualTo("install-new");
        }
    }

    @Test
    @DisplayName("Should change nothing for a signed token event whose timestamp is not a time")
    void anEventThatCannotBeOrderedChangesNothing() {
        accept(CREATE, "install-1", "1683038400");

        for (String timestamp : new String[] {"yesterday", "-5", "1683038400.5", "9999999999999999999"}) {
            VerifiedWebhook undated = installationWebhook(CREATE, "install-2", timestamp);
            assertThat(undated.signedAt()).isEmpty();
            StepVerifier.create(auth.acceptInstallationToken(undated))
                .expectErrorSatisfies(error -> assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.AUTHENTICATION))
                .verify(TIMEOUT);
        }
        assertThat(storedToken()).isEqualTo("install-1");
    }

    @Test
    @DisplayName("Should read the timestamp of a signed delivery as its time, and give an unsigned delivery none")
    void theTimeOfADeliveryIsTheOneItsSignatureCovers() {
        assertThat(installationWebhook(CREATE, "install-1", "1683038404").signedAt())
            .contains(java.time.Instant.ofEpochSecond(1683038404));
        // A number of milliseconds is read as one
        assertThat(installationWebhook(CREATE, "install-1", "1683038404039").signedAt())
            .contains(java.time.Instant.ofEpochMilli(1683038404039L));
        assertThat(unsignedInstallationWebhook(CREATE, "install-1").signedAt()).isEmpty();
    }
}
