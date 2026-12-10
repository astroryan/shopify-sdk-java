package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import okhttp3.mockwebserver.SocketPolicy;
import okio.Buffer;
import okio.GzipSink;
import okio.Okio;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The Reactor Netty transport against a local mock server.
 */
class ReactorNettyHttpTransportTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private MockWebServer server;
    private ReactorNettyHttpTransport transport;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        transport = new ReactorNettyHttpTransport(Duration.ofSeconds(5), Duration.ofMillis(500));
    }

    @AfterEach
    void tearDown() throws IOException {
        transport.close();
        server.shutdown();
    }

    private URI uri(String path) {
        // The IP address: resolving the host name of the mock server can take seconds
        return URI.create("http://127.0.0.1:" + server.getPort() + path);
    }

    @Test
    @DisplayName("Should send method, headers and the body bytes, and return status, headers and body")
    void exchangesRequestAndResponse() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(201).setBody("{\"name\":\"café\"}")
            .addHeader("X-Request-Id", "r-1").addHeader("Set-Thing", "a").addHeader("Set-Thing", "b"));
        byte[] body = "{\"title\":\"Größe\"}".getBytes(StandardCharsets.UTF_8);

        StepVerifier.create(transport.exchange(new HttpCall("PUT", uri("/things/1?x=1"),
                Map.of("Content-Type", List.of("application/json"), "X-Custom", List.of("v")), body)))
            .assertNext(result -> {
                assertThat(result.status()).isEqualTo(201);
                assertThat(result.bodyText()).isEqualTo("{\"name\":\"café\"}");
                // Header names are matched whatever their case
                assertThat(result.header("x-request-id")).isEqualTo("r-1");
                assertThat(result.headers().get("set-thing")).containsExactly("a", "b");
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("PUT");
        assertThat(request.getPath()).isEqualTo("/things/1?x=1");
        assertThat(request.getHeader("X-Custom")).isEqualTo("v");
        assertThat(request.getHeader("Content-Length")).isEqualTo(String.valueOf(body.length));
        assertThat(request.getBody().readByteArray()).isEqualTo(body);
    }

    @Test
    @DisplayName("Should return an error status as a response, not as a failure")
    void returnsErrorStatusAsResult() {
        server.enqueue(new MockResponse().setResponseCode(503).setBody("down"));

        StepVerifier.create(transport.exchange(new HttpCall("GET", uri("/"), Map.of(), null)))
            .assertNext(result -> {
                assertThat(result.status()).isEqualTo(503);
                assertThat(result.isSuccess()).isFalse();
                assertThat(result.bodyText()).isEqualTo("down");
            })
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should return a response without a body as an empty body")
    void returnsEmptyBody() {
        server.enqueue(new MockResponse().setResponseCode(204));

        StepVerifier.create(transport.exchange(new HttpCall("DELETE", uri("/things/1"), Map.of(), null)))
            .assertNext(result -> assertThat(result.body()).isEmpty())
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should ask for compression and decompress the response")
    void decompressesResponse() throws Exception {
        Buffer compressed = new Buffer();
        try (var sink = Okio.buffer(new GzipSink(compressed))) {
            sink.writeUtf8("{\"compressed\":true}");
        }
        server.enqueue(new MockResponse().setBody(compressed).addHeader("Content-Encoding", "gzip"));

        StepVerifier.create(transport.exchange(new HttpCall("GET", uri("/"), Map.of(), null)))
            .assertNext(result -> assertThat(result.bodyText()).isEqualTo("{\"compressed\":true}"))
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getHeader("Accept-Encoding")).contains("gzip");
    }

    @Test
    @DisplayName("Should give up a response body that is longer than the limit, counted after decompression, also without a length")
    void refusesAResponseOverTheLimit() throws Exception {
        transport.close();
        transport = new ReactorNettyHttpTransport(Duration.ofSeconds(5), Duration.ofSeconds(5), 1024);
        String large = "x".repeat(5000);
        Buffer compressed = new Buffer();
        try (var sink = Okio.buffer(new GzipSink(compressed))) {
            sink.writeUtf8(large);
        }
        // Small on the wire, long once decompressed; then chunked, so no Content-Length says it; then within the limit
        assertThat(compressed.size()).isLessThan(1024);
        server.enqueue(new MockResponse().setBody(compressed).addHeader("Content-Encoding", "gzip"));
        server.enqueue(new MockResponse().setChunkedBody(large, 512));
        server.enqueue(new MockResponse().setBody("x".repeat(1024)));

        for (int i = 0; i < 2; i++) {
            StepVerifier.create(transport.exchange(new HttpCall("GET", uri("/"), Map.of(), null)))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(CommerceException.class).hasMessageContaining("limit of 1024 bytes");
                    assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.TRANSPORT);
                })
                .verify(TIMEOUT);
        }
        StepVerifier.create(transport.exchange(new HttpCall("GET", uri("/"), Map.of(), null)))
            .assertNext(result -> assertThat(result.body()).hasSize(1024))
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should reuse the connection for consecutive requests")
    void reusesConnection() throws Exception {
        server.enqueue(new MockResponse().setBody("1"));
        transport.exchange(new HttpCall("GET", uri("/"), Map.of(), null)).block(TIMEOUT);
        // The sequence number counts the requests on one connection
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getSequenceNumber()).isEqualTo(0);

        // Reactor Netty completes the subscriber first and gives the connection back to the pool right after, on
        // its own thread: a request sent the moment block() returns can be too early for it and open a second
        // connection. So this does not hold the very next request to the first connection, but a following one.
        org.awaitility.Awaitility.await().atMost(TIMEOUT).untilAsserted(() -> {
            server.enqueue(new MockResponse().setBody("2"));
            transport.exchange(new HttpCall("GET", uri("/"), Map.of(), null)).block(TIMEOUT);
            assertThat(server.takeRequest(1, TimeUnit.SECONDS).getSequenceNumber()).isPositive();
        });
    }

    @Test
    @DisplayName("Should fail when no response arrives within the response timeout")
    void failsOnResponseTimeout() {
        server.enqueue(new MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE));

        StepVerifier.create(transport.exchange(new HttpCall("GET", uri("/"), Map.of(), null)))
            .expectErrorSatisfies(error ->
                assertThat(error).isInstanceOf(io.netty.handler.timeout.ReadTimeoutException.class))
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should fail when the connection cannot be made")
    void failsOnConnectionFailure() throws IOException {
        URI uri = uri("/");
        server.shutdown();

        StepVerifier.create(transport.exchange(new HttpCall("GET", uri, Map.of(), null)))
            .expectError()
            .verify(TIMEOUT);
    }
}
