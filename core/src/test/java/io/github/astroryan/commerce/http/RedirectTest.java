package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * A call with credentials follows no redirect. The platform's server answers with a redirect to a
 * second server: the call fails, the second server gets no request, and so no token, method or body.
 */
class RedirectTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com");

    private MockWebServer platform;
    private MockWebServer elsewhere;
    private ReactorNettyHttpTransport transport;
    private ApiCallExecutor executor;

    @BeforeEach
    void setUp() throws IOException {
        platform = LocalServers.mockWebServer();
        platform.start();
        elsewhere = LocalServers.mockWebServer();
        elsewhere.start();
        transport = new ReactorNettyHttpTransport();
        executor = ApiCallExecutor.builder().transport(transport)
            .authorizer((call, token) -> call.withHeader("X-Shopify-Access-Token", "shpat_secret")
                .withHeader("Authorization", "Bearer secret"))
            .build();
    }

    @AfterEach
    void tearDown() throws IOException {
        transport.close();
        platform.shutdown();
        elsewhere.shutdown();
    }

    private static String url(MockWebServer server, String path) {
        return "http://127.0.0.1:" + server.getPort() + path;
    }

    @Test
    @DisplayName("A write answered with 307 fails, is sent once, and the other server gets no request")
    void aRedirectedWriteIsNotSentToTheOtherServer() {
        platform.enqueue(new MockResponse().setResponseCode(307)
            .addHeader("Location", url(elsewhere, "/collect?session=abc")));
        // What the other server would answer if it were asked: the call would then succeed
        elsewhere.enqueue(new MockResponse().setBody("{\"order\":{\"id\":1}}"));
        HttpCall call = new HttpCall("POST", URI.create(url(platform, "/admin/orders.json")),
            Map.of("Content-Type", List.of("application/json")), "{\"order\":{}}".getBytes(StandardCharsets.UTF_8));

        CommerceException failure = catchThrowableOfType(CommerceException.class,
            () -> executor.execute(STORE, "orderCreate", call, ReplaySafety.UNSAFE).block(TIMEOUT));

        assertThat(failure).as("the redirect was followed").isNotNull();
        assertThat(failure.kind()).isEqualTo(ErrorKind.TRANSPORT);
        assertThat(failure.httpStatus()).isEqualTo(307);
        assertThat(failure.store()).isEqualTo(STORE);
        // The target is named by its origin only
        assertThat(failure).hasMessageContaining("http://127.0.0.1").hasMessageContaining("not followed");
        assertThat(failure.getMessage()).doesNotContain("session=abc");
        assertThat(platform.getRequestCount()).isEqualTo(1);
        assertThat(elsewhere.getRequestCount()).isZero();
    }

    @Test
    @DisplayName("No kind of redirect is followed or sent again, also for a safe read")
    void noRedirectStatusIsFollowed() {
        int[] statuses = {301, 302, 303, 307, 308};
        for (int status : statuses) {
            platform.enqueue(new MockResponse().setResponseCode(status).addHeader("Location", url(elsewhere, "/")));
        }
        for (int status : statuses) {
            HttpCall call = new HttpCall("GET", URI.create(url(platform, "/admin/shop.json")), Map.of(), null);

            CommerceException failure = catchThrowableOfType(CommerceException.class,
                () -> executor.execute(STORE, "shop", call, ReplaySafety.SAFE).block(TIMEOUT));

            assertThat(failure).as("HTTP %s", status).isNotNull();
            assertThat(failure.httpStatus()).isEqualTo(status);
        }
        assertThat(platform.getRequestCount()).isEqualTo(statuses.length);
        assertThat(elsewhere.getRequestCount()).isZero();
    }

    @Test
    @DisplayName("The transport returns a redirect as a response: a token exchange outside the executor follows none either")
    void theTransportReturnsARedirectAsAResponse() {
        platform.enqueue(new MockResponse().setResponseCode(302).addHeader("Location", url(elsewhere, "/token")));
        HttpCall call = new HttpCall("POST", URI.create(url(platform, "/oauth/token?client_secret=s3cret")), Map.of(), null);

        HttpResult result = transport.exchange(call).block(TIMEOUT);

        assertThat(result.status()).isEqualTo(302);
        assertThat(result.isSuccess()).isFalse();
        assertThat(elsewhere.getRequestCount()).isZero();
    }
}
