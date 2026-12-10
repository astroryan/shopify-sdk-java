package io.github.astroryan.commerce.cafe24.auth;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The authorization code flow and the app-launch check, against a mock mall. */
class Cafe24AuthTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef MALL = StoreRef.of(Platform.CAFE24, "acmemall");

    private MockWebServer server;
    private CommerceRuntime runtime;
    private Cafe24Auth auth;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        runtime = CommerceRuntime.builder().build();
        auth = Cafe24.create(Cafe24App.builder().clientId("app-id").clientSecret("app-secret")
            .scopes("read_product", "mall.read_order").redirectUri("https://app.example/callback").build(),
            runtime, "http://127.0.0.1:" + server.getPort()).auth();
    }

    @AfterEach
    void tearDown() throws IOException {
        runtime.close();
        server.shutdown();
    }

    @Test
    void theAuthorizationUrlIsOnTheMallsHostWithPrefixedScopes() {
        // On the real host; the documentation's example writes the scopes as mall.read_product+mall.read_order
        Cafe24Auth real = Cafe24.create(Cafe24App.builder().clientId("app-id").clientSecret("app-secret")
            .scopes("read_product", "mall.read_order").redirectUri("https://app.example/callback").build(), runtime).auth();

        URI url = real.authorizationUrl(MALL, "xyz789");

        assertThat(url).hasToString("https://acmemall.cafe24api.com/api/v2/oauth/authorize?response_type=code&client_id=app-id"
            + "&state=xyz789&redirect_uri=https%3A%2F%2Fapp.example%2Fcallback&scope=mall.read_product+mall.read_order");
    }

    @Test
    void theCallbackIsCompletedByExchangingTheCodeAndSavingTheToken() throws Exception {
        server.enqueue(new MockResponse().addHeader("Content-Type", "application/json").setBody("""
            {"access_token":"access-1","expires_at":"2026-12-09T14:00:00.000","refresh_token":"refresh-1",
             "refresh_token_expires_at":"2026-12-23T12:00:00.000","mall_id":"acmemall","scopes":["mall.read_product"],
             "issued_at":"2026-12-09T12:00:00.000","shop_no":"1","token_type":"Bearer"}"""));

        StoreToken token = auth.complete(MALL, Map.of("code", "the-code", "state", "xyz789"), "xyz789").block(TIMEOUT);

        assertThat(token.accessToken()).isEqualTo("access-1");
        assertThat(runtime.tokenStore().load(MALL).block()).isEqualTo(token);
        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/api/v2/oauth/token");
        assertThat(request.getHeader("Authorization"))
            .isEqualTo("Basic " + Base64.getEncoder().encodeToString("app-id:app-secret".getBytes()));
        assertThat(request.getHeader("Content-Type")).startsWith("application/x-www-form-urlencoded");
        // The secret is in the Basic header only
        assertThat(request.getBody().readUtf8())
            .isEqualTo("grant_type=authorization_code&code=the-code&redirect_uri=https%3A%2F%2Fapp.example%2Fcallback");
    }

    @Test
    void aCallbackWithAnotherStateAnErrorOrNoCodeSendsNothing() {
        assertThatThrownBy(() -> auth.complete(MALL, Map.of("code", "c", "state", "other"), "xyz789").block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, failure -> assertThat(failure.kind()).isEqualTo(ErrorKind.AUTHENTICATION));
        assertThatThrownBy(() -> auth.complete(MALL, Map.of("code", "c"), "xyz789").block(TIMEOUT))
            .isInstanceOf(CommerceException.class);
        assertThatThrownBy(() -> auth.complete(MALL, Map.of("state", "xyz789"), "xyz789").block(TIMEOUT))
            .isInstanceOf(CommerceException.class);
        assertThatThrownBy(() -> auth.complete(MALL, Map.of("error", "access_denied", "error_description", "The user denied",
            "state", "xyz789", "trace_id", "trace-1"), "xyz789").block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, failure -> {
                assertThat(failure.platformCode()).isEqualTo("access_denied");
                assertThat(failure.requestId()).isEqualTo("trace-1");
            });

        assertThat(server.getRequestCount()).isZero();
        assertThat(runtime.tokenStore().load(MALL).block()).isNull();
    }

    @Test
    void aCodeThatCafe24RejectsAsksForANewAuthorization() {
        server.enqueue(new MockResponse().setResponseCode(401).addHeader("Content-Type", "application/json")
            .setBody("{\"error\":\"invalid_grant\",\"error_description\":\"Invalid code\"}"));

        assertThatThrownBy(() -> auth.complete(MALL, Map.of("code", "used", "state", "s"), "s").block(TIMEOUT))
            .isInstanceOf(ReauthorizationRequiredException.class);
        assertThat(runtime.tokenStore().load(MALL).block()).isNull();
    }

    @Test
    void anAppLaunchIsAcceptedOnlyWithTheSignatureOfItsParameters() {
        Map<String, String> query = new HashMap<>(Map.of("mall_id", "acmemall", "shop_no", "1", "user_id", "admin",
            "user_name", "Kim Admin", "user_type", "P", "lang", "ko_KR", "nation", "KR", "is_multi_shop", "T",
            "timestamp", "1765270800"));
        query.put("hmac", Cafe24AppLaunch.signature("app-secret", query));

        assertThat(auth.verifyAppLaunch(query)).isEqualTo(MALL);

        Map<String, String> otherMall = new HashMap<>(query);
        otherMall.put("mall_id", "othermall");
        assertThatThrownBy(() -> auth.verifyAppLaunch(otherMall))
            .isInstanceOfSatisfying(CommerceException.class, failure -> assertThat(failure.kind()).isEqualTo(ErrorKind.AUTHENTICATION));
        Map<String, String> unsigned = new HashMap<>(query);
        unsigned.remove("hmac");
        assertThatThrownBy(() -> auth.verifyAppLaunch(unsigned)).isInstanceOf(CommerceException.class);
        // The signed text is the other parameters sorted by name: a signature made with another key is refused
        Map<String, String> otherKey = new HashMap<>(query);
        otherKey.put("hmac", Cafe24AppLaunch.signature("not-the-secret", query));
        assertThatThrownBy(() -> auth.verifyAppLaunch(otherKey)).isInstanceOf(CommerceException.class);
    }
}
