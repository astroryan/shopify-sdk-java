package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import okhttp3.mockwebserver.RecordedRequest;
import org.assertj.core.data.Offset;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** App authorization against a mock server: what is verified, what is sent and signed, what is stored. */
class ShoplineGlobalAuthTest extends MockStoreTest {

    private Map<String, String> signed(Map<String, String> parameters) {
        Map<String, String> result = new LinkedHashMap<>(parameters);
        result.put("sign", signer.signQuery(result));
        return result;
    }

    private Map<String, String> callback(String code, String customField) {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("appkey", APP_KEY);
        parameters.put("code", code);
        parameters.put("customField", customField);
        parameters.put("handle", "acme");
        parameters.put("timestamp", String.valueOf(System.currentTimeMillis()));
        return signed(parameters);
    }

    @Test
    void theAuthorizationUrlHasShoplinesParameterNamesAndTheStateAsCustomField() {
        String url = shoplineGlobal.auth().authorizationUrl(STORE, "state 1").toString();

        assertThat(url).isEqualTo(baseUrl + "/admin/oauth-web/#/oauth/authorize?appKey=test-app-key&responseType=code"
            + "&scope=read_products%2Cread_orders&redirectUri=https%3A%2F%2Fapp.example%2Fcallback%3Fa%3D1&customField=state%201");
        assertThat(ShoplineGlobal.create(APP, runtime).auth().authorizationUrl(STORE, null).toString())
            .startsWith("https://acme.myshopline.com/admin/oauth-web/#/oauth/authorize?appKey=").doesNotContain("customField");
    }

    @Test
    void anInstallRequestIsVerifiedBySignatureTimestampAndAppKey() {
        Map<String, String> query = new LinkedHashMap<>();
        query.put("appkey", APP_KEY);
        query.put("handle", "acme");
        query.put("lang", "en");
        query.put("timestamp", String.valueOf(System.currentTimeMillis()));

        assertThat(shoplineGlobal.auth().verifyInstallRequest(signed(query))).isEqualTo(STORE);

        Map<String, String> tampered = signed(query);
        tampered.put("handle", "other");
        assertThatThrownBy(() -> shoplineGlobal.auth().verifyInstallRequest(tampered))
            .isInstanceOf(CommerceException.class).hasMessageContaining("signature");

        Map<String, String> old = new LinkedHashMap<>(query);
        old.put("timestamp", String.valueOf(Instant.now().minus(Duration.ofMinutes(11)).toEpochMilli()));
        assertThatThrownBy(() -> shoplineGlobal.auth().verifyInstallRequest(signed(old)))
            .isInstanceOf(CommerceException.class).hasMessageContaining("timestamp");

        Map<String, String> otherApp = new LinkedHashMap<>(query);
        otherApp.put("appkey", "another-app");
        assertThatThrownBy(() -> shoplineGlobal.auth().verifyInstallRequest(signed(otherApp)))
            .isInstanceOfSatisfying(CommerceException.class, e -> assertThat(e.kind()).isEqualTo(ErrorKind.AUTHENTICATION));
    }

    @Test
    void theCallbackIsExchangedWithASignedTokenRequestAndTheTokenIsSaved() throws Exception {
        server.enqueue(json(200, tokenEnvelope("token-1", "2030-01-02T03:04:05.678+00:00")));

        StoreToken token = shoplineGlobal.auth().complete(STORE, callback("c0de", "state-1"), "state-1").block(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/admin/oauth/token/create");
        String body = request.getBody().readUtf8();
        assertThat(body).isEqualTo("{\"code\":\"c0de\"}");
        assertThat(request.getHeader("Content-Type")).isEqualTo("application/json");
        assertThat(request.getHeader("appkey")).isEqualTo(APP_KEY);
        String timestamp = request.getHeader("timestamp");
        assertThat(Long.parseLong(timestamp)).isCloseTo(System.currentTimeMillis(), Offset.offset(60_000L));
        assertThat(request.getHeader("sign")).isEqualTo(signer.signBody(body, timestamp));
        assertThat(request.getHeader("Authorization")).isNull();

        assertThat(token.accessToken()).isEqualTo("token-1");
        assertThat(token.accessExpiresAt()).isEqualTo(Instant.parse("2030-01-02T03:04:05.678Z"));
        assertThat(token.refreshToken()).isNull();
        assertThat(token.scopes()).containsExactlyInAnyOrder("read_products", "read_orders");
        assertThat(runtime.tokenStore().load(STORE).block(TIMEOUT)).isEqualTo(token);
    }

    @Test
    void aCallbackThatIsNotShoplinesSendsNothing() {
        Map<String, String> wrongState = callback("c0de", "state-2");
        assertThatThrownBy(() -> shoplineGlobal.auth().complete(STORE, wrongState, "state-1").block(TIMEOUT))
            .isInstanceOf(CommerceException.class).hasMessageContaining("customField");

        Map<String, String> forged = callback("c0de", "state-1");
        forged.put("code", "another-code");
        assertThatThrownBy(() -> shoplineGlobal.auth().complete(STORE, forged, "state-1").block(TIMEOUT))
            .isInstanceOf(CommerceException.class).hasMessageContaining("signature");

        Map<String, String> otherStore = callback("c0de", "state-1");
        assertThatThrownBy(() -> shoplineGlobal.auth()
            .complete(StoreRef.of(STORE.platform(), "other"), otherStore, "state-1").block(TIMEOUT))
            .isInstanceOf(CommerceException.class).hasMessageContaining("handle");

        assertThat(server.getRequestCount()).isZero();
        assertThat(runtime.tokenStore().load(STORE).block(TIMEOUT)).isNull();
    }

    @Test
    void anExpiredAuthorizationCodeNeedsANewAuthorization() {
        server.enqueue(json(200, "{\"code\":500,\"i18nCode\":\"OAUTH_CODE_INVALID\",\"message\":\"code expired\",\"data\":null,\"traceId\":\"trace-9\"}"));

        assertThatThrownBy(() -> shoplineGlobal.auth().complete(STORE, callback("old", "s"), "s").block(TIMEOUT))
            .isInstanceOfSatisfying(ReauthorizationRequiredException.class, e -> {
                assertThat(e.platformCode()).isEqualTo("OAUTH_CODE_INVALID");
                assertThat(e.requestId()).isEqualTo("trace-9");
                assertThat(e.store()).isEqualTo(STORE);
            });
        assertThat(runtime.tokenStore().load(STORE).block(TIMEOUT)).isNull();
    }

    @Test
    void aRefreshIsASignedRequestWithoutBodyAndWithoutRefreshToken() throws Exception {
        server.enqueue(json(200, tokenEnvelope("token-2", "2030-01-02T13:04:05.678+00:00")));
        StoreToken current = new StoreToken("token-1", Instant.now().plusSeconds(60), null, null, null);

        StoreToken fresh = shoplineGlobal.auth().refresh(STORE, current).block(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/admin/oauth/token/refresh");
        assertThat(request.getBodySize()).isZero();
        assertThat(request.getHeader("appkey")).isEqualTo(APP_KEY);
        assertThat(request.getHeader("sign")).isEqualTo(signer.signBody("", request.getHeader("timestamp")));
        assertThat(fresh.accessToken()).isEqualTo("token-2");
        assertThat(fresh.accessExpiresAt()).isEqualTo(Instant.parse("2030-01-02T13:04:05.678Z"));
        // The caller saves it (TokenStore.refreshExclusively)
        assertThat(runtime.tokenStore().load(STORE).block(TIMEOUT)).isNull();
    }

    @Test
    void aRefreshTheStoreRejectsNeedsANewAuthorizationAndABusyOneDoesNot() {
        StoreToken current = new StoreToken("token-1", Instant.now().plusSeconds(60), null, null, null);
        // The documentation does not say whether the HTTP status is 500 too: both are read
        server.enqueue(json(500, "{\"code\":500,\"i18nCode\":\"STORE_NOT_INSTALL_APP\",\"message\":null,\"data\":null,\"traceId\":\"t\"}"));
        server.enqueue(json(200, "{\"code\":500,\"i18nCode\":\"REQUEST_FREQUENTLY\",\"message\":null,\"data\":null,\"traceId\":\"t\"}"));

        assertThatThrownBy(() -> shoplineGlobal.auth().refresh(STORE, current).block(TIMEOUT))
            .isInstanceOf(ReauthorizationRequiredException.class);
        assertThatThrownBy(() -> shoplineGlobal.auth().refresh(STORE, current).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> {
                assertThat(e.kind()).isEqualTo(ErrorKind.RATE_LIMITED);
                assertThat(e.platformCode()).isEqualTo("REQUEST_FREQUENTLY");
            });
    }

    @Test
    void aTokenWithoutExpiryIsAPrivateAppsAndIsNotRefreshed() {
        assertThatThrownBy(() -> shoplineGlobal.auth().refresh(STORE, StoreToken.nonExpiring("private-token")).block(TIMEOUT))
            .isInstanceOf(ReauthorizationRequiredException.class);
        assertThat(server.getRequestCount()).isZero();
    }
}
