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
        server = new MockWebServer();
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

    @Test
    @DisplayName("Should name the store from resource_owner_id when the merchant was not known before")
    void namesTheStoreFromTheTokenAnswer() {
        server.enqueue(json(200, TOKEN_ANSWER));

        // No state came back: the documentation does not promise one
        StepVerifier.create(auth.complete(Map.of("code", "code-1"), "state-1")).expectNext(STORE).expectComplete().verify(TIMEOUT);

        assertThat(runtime.tokenStore().load(STORE).block().accessToken()).isEqualTo("access-1");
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

        StepVerifier.create(auth.complete(other, Map.of("code", "code-1"), "state-1"))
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

    private VerifiedWebhook installationWebhook(String topic, String token) {
        String body = "{\"event\":\"AccessToken\",\"is_devstore\":true,\"merchant_id\":\"" + MERCHANT + "\",\"resource\":{"
            + "\"_id\":\"645120c39b5a04000df887cc\",\"application_id\":\"642e3aed696d9f000e94c99c\",\"expires_in\":9999999999,"
            + "\"is_app_installation_token\":true,\"scopes\":\"products orders pages addon_products\",\"token\":\"" + token + "\"},"
            + "\"topic\":\"" + topic + "\",\"trace_id\":\"79021955-9239-4435-a6bc-62dc2a685eca\",\"ts\":\"1683038404039389949\"}";
        // Unsigned deliveries are accepted for this merchant only to build a VerifiedWebhook here
        return new ShoplineAsiaWebhookVerifier(ShoplineAsiaApp.builder("sdk-test").unsignedWebhookMerchantId(MERCHANT).build(),
            CommerceJson.mapper()).verify(new WebhookRequest(body.getBytes(StandardCharsets.UTF_8), Map.of(), Map.of()));
    }

    @Test
    @DisplayName("Should save an installation token as a token that does not expire, and delete it when it is revoked")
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
}
