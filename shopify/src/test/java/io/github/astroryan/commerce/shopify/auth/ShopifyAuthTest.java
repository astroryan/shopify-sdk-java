package io.github.astroryan.commerce.shopify.auth;

import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.shopify.MockShopify;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** Every grant of the Admin API token on a mock server, as Shopify's access token pages describe them. */
class ShopifyAuthTest {

    private static final String EXPIRING_TOKEN = """
        {"access_token": "access-2", "scope": "read_products,write_products", "expires_in": 3600,
         "refresh_token": "refresh-2", "refresh_token_expires_in": 7776000}""";

    // The grants count a token's lifetime on this clock, which stands still
    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-09T03:00:00Z"), ZoneOffset.UTC);

    private final MockShopify mock = new MockShopify(false, CLOCK);
    private final ShopifyAuth auth = mock.shopify.auth();

    @AfterEach
    void close() {
        mock.close();
    }

    @Test
    void theAuthorizationUrlNamesClientScopesRedirectAndState() {
        URI url = auth.authorizationUrl(MockShopify.STORE, "nonce-1");

        assertThat(url.getPath()).isEqualTo("/admin/oauth/authorize");
        assertThat(url.getRawQuery()).isEqualTo("client_id=test-client-id&scope=read_products%2Cwrite_products"
            + "&redirect_uri=https%3A%2F%2Fapp.example%2Fcallback&state=nonce-1");
    }

    @Test
    void theAuthorizationCodeIsExchangedForAnExpiringTokenThatIsSaved() {
        mock.enqueueJson(EXPIRING_TOKEN);

        StoreToken token = auth.complete(MockShopify.STORE, callback("nonce-1"), "nonce-1").block();

        RecordedRequest request = mock.takeRequest();
        assertThat(request.getPath()).isEqualTo("/admin/oauth/access_token");
        assertThat(request.getHeader("Content-Type")).startsWith("application/x-www-form-urlencoded");
        assertThat(request.getBody().readUtf8()).isEqualTo("client_id=test-client-id&client_secret=test-client-secret&code=code-1&expiring=1");
        assertThat(token.accessToken()).isEqualTo("access-2");
        assertThat(token.refreshToken()).isEqualTo("refresh-2");
        assertThat(token.scopes()).containsExactlyInAnyOrder("read_products", "write_products");
        assertThat(token.accessExpiresAt()).isEqualTo(CLOCK.instant().plus(Duration.ofHours(1)));
        assertThat(token.refreshExpiresAt()).isEqualTo(CLOCK.instant().plus(Duration.ofDays(90)));
        assertThat(mock.storedToken()).isEqualTo(token);
    }

    @Test
    void aCallbackWithAWrongSignatureStateOrShopIsRefusedBeforeAnyRequest() {
        Map<String, String> forged = callback("nonce-1");
        forged.put("code", "another-code");
        Map<String, String> otherShop = signed(Map.of("code", "code-1", "shop", "other.myshopify.com", "state", "nonce-1", "timestamp", "1765270000"));

        assertThat(refused(forged, "nonce-1")).hasMessageContaining("hmac");
        assertThat(refused(callback("nonce-1"), "nonce-2")).hasMessageContaining("state");
        assertThat(refused(otherShop, "nonce-1")).hasMessageContaining("another shop");
        assertThat(mock.server.getRequestCount()).isZero();
        assertThat(mock.storedToken()).isNull();
    }

    @Test
    void aSessionTokenIsExchangedForAnExpiringOfflineToken() {
        mock.enqueueJson(EXPIRING_TOKEN);

        StoreToken token = auth.exchangeSessionToken(MockShopify.STORE, "session.jwt.token").block();

        assertThat(mock.takeRequest().getBody().readUtf8()).isEqualTo("client_id=test-client-id&client_secret=test-client-secret"
            + "&grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Atoken-exchange&subject_token=session.jwt.token"
            + "&subject_token_type=urn%3Aietf%3Aparams%3Aoauth%3Atoken-type%3Aid_token"
            + "&requested_token_type=urn%3Ashopify%3Aparams%3Aoauth%3Atoken-type%3Aoffline-access-token&expiring=1");
        assertThat(mock.storedToken()).isEqualTo(token);
        assertThat(token.refreshToken()).isEqualTo("refresh-2");
    }

    @Test
    void clientCredentialsGiveATokenWithoutRefreshTokenThatIsAskedForAgain() {
        try (MockShopify ownStores = new MockShopify(true, CLOCK)) {
            ownStores.enqueueJson("{\"access_token\": \"access-1\", \"scope\": \"read_products\", \"expires_in\": 86399}");
            ownStores.enqueueJson("{\"access_token\": \"access-2\", \"scope\": \"read_products\", \"expires_in\": 86399}");

            StoreToken first = ownStores.shopify.auth().clientCredentials(MockShopify.STORE).block();
            StoreToken second = ownStores.shopify.auth().refresh(MockShopify.STORE, first).block();

            assertThat(ownStores.takeRequest().getBody().readUtf8())
                .isEqualTo("client_id=test-client-id&client_secret=test-client-secret&grant_type=client_credentials");
            assertThat(ownStores.takeRequest().getBody().readUtf8()).contains("grant_type=client_credentials");
            assertThat(first.refreshToken()).isNull();
            assertThat(first.accessExpiresAt()).isEqualTo(CLOCK.instant().plusSeconds(86399));
            assertThat(ownStores.storedToken()).isEqualTo(first);
            assertThat(second.accessToken()).isEqualTo("access-2");
        }
    }

    @Test
    void aRefreshSendsTheRefreshTokenAndReturnsTheRotatedPair() {
        mock.enqueueJson(EXPIRING_TOKEN);
        StoreToken current = new StoreToken("access-1", Instant.now().plusSeconds(10), "refresh-1", null, Set.of());

        StoreToken fresh = auth.refresh(MockShopify.STORE, current).block();

        assertThat(mock.takeRequest().getBody().readUtf8()).isEqualTo(
            "client_id=test-client-id&client_secret=test-client-secret&grant_type=refresh_token&refresh_token=refresh-1");
        assertThat(fresh.accessToken()).isEqualTo("access-2");
        assertThat(fresh.refreshToken()).isEqualTo("refresh-2");
        // the caller saves it, inside the exclusive section of the token store
        assertThat(mock.storedToken()).isNull();
    }

    @Test
    void aRefusedRefreshNeedsANewAuthorizationAndAnUnknownOutcomeDoesNot() {
        StoreToken current = new StoreToken("access-1", Instant.now().plusSeconds(10), "refresh-1", null, Set.of());
        mock.enqueue(401, "{\"error\": \"invalid_request\"}");
        mock.enqueue(503, "");

        CommerceException refused = catchThrowableOfType(CommerceException.class, () -> auth.refresh(MockShopify.STORE, current).block());
        CommerceException unknown = catchThrowableOfType(CommerceException.class, () -> auth.refresh(MockShopify.STORE, current).block());

        assertThat(refused).isInstanceOf(ReauthorizationRequiredException.class);
        assertThat(refused.platformCode()).isEqualTo("invalid_request");
        assertThat(refused.httpStatus()).isEqualTo(401);
        assertThat(unknown.kind()).isEqualTo(ErrorKind.SERVER);
    }

    @Test
    void aTokenWithoutRefreshTokenCannotBeRenewed() {
        StoreToken online = new StoreToken("access-1", Instant.now().plusSeconds(10), null, null, Set.of());

        CommerceException failure = catchThrowableOfType(CommerceException.class, () -> auth.refresh(MockShopify.STORE, online).block());

        assertThat(failure).isInstanceOf(ReauthorizationRequiredException.class);
        assertThat(mock.server.getRequestCount()).isZero();
    }

    private CommerceException refused(Map<String, String> callback, String expectedState) {
        CommerceException failure = catchThrowableOfType(CommerceException.class,
            () -> auth.complete(MockShopify.STORE, callback, expectedState).block());
        assertThat(failure.kind()).isEqualTo(ErrorKind.AUTHENTICATION);
        return failure;
    }

    private static Map<String, String> callback(String state) {
        return signed(Map.of("code", "code-1", "shop", MockShopify.STORE.storeId(), "state", state, "timestamp", "1765270000"));
    }

    // As Shopify signs a callback: hex HMAC-SHA256 of the parameters sorted by name
    private static Map<String, String> signed(Map<String, String> parameters) {
        String message = parameters.entrySet().stream().sorted(Map.Entry.comparingByKey())
            .map(parameter -> parameter.getKey() + "=" + parameter.getValue()).reduce((a, b) -> a + "&" + b).orElseThrow();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(MockShopify.CLIENT_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            Map<String, String> signed = new HashMap<>(parameters);
            signed.put("hmac", HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8))));
            return signed;
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
