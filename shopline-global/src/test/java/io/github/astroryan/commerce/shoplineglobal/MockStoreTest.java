package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.shoplineglobal.auth.ShoplineGlobalSigner;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** A mock server in the place of {@code https://acme.myshopline.com}, and the entry class pointed at it. */
abstract class MockStoreTest {

    static final Duration TIMEOUT = Duration.ofSeconds(15);
    static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");
    static final String APP_KEY = "test-app-key";
    static final String APP_SECRET = "test-app-secret";
    static final ShoplineGlobalApp APP = ShoplineGlobalApp.builder().appKey(APP_KEY).appSecret(APP_SECRET)
        .scopes("read_products", "read_orders").redirectUri("https://app.example/callback?a=1").build();

    final ShoplineGlobalSigner signer = new ShoplineGlobalSigner(APP_SECRET);
    /** The time of the authorization, standing still at the start of the test: what it signs with and checks against. */
    final Clock clock = Clock.fixed(Instant.now(), ZoneOffset.UTC);
    MockWebServer server;
    String baseUrl;
    CommerceRuntime runtime;
    ShoplineGlobal shoplineGlobal;

    @BeforeEach
    void startServer() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        runtime = CommerceRuntime.builder().build();
        // The address, not "localhost": the name is tried on IPv6 first, which costs the connect timeout
        baseUrl = "http://127.0.0.1:" + server.getPort();
        shoplineGlobal = ShoplineGlobal.create(APP, runtime, baseUrl, clock);
    }

    @AfterEach
    void stopServer() throws IOException {
        runtime.close();
        server.shutdown();
    }

    /** Stores a token that expires in five hours: no refresh is due. */
    void storeToken(String accessToken) {
        runtime.tokenStore().save(STORE, new StoreToken(accessToken, Instant.now().plus(Duration.ofHours(5)), null, null, Set.of()))
            .block(TIMEOUT);
    }

    static MockResponse json(int status, String body) {
        return new MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body);
    }

    static String tokenEnvelope(String accessToken, String expireTime) {
        return "{\"code\":200,\"i18nCode\":\"SUCCESS\",\"message\":null,\"data\":{\"accessToken\":\"" + accessToken
            + "\",\"expireTime\":\"" + expireTime + "\",\"scope\":\"read_products,read_orders\"},\"traceId\":\"trace-token\"}";
    }

    RecordedRequest takeRequest() throws InterruptedException {
        return server.takeRequest(5, TimeUnit.SECONDS);
    }
}
