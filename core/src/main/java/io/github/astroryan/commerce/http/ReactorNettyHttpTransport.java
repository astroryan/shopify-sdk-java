package io.github.astroryan.commerce.http;

import io.netty.channel.ChannelOption;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The transport of the SDK: one Reactor Netty client with one connection pool, shared by all
 * platforms and stores. Responses are decompressed and redirects are followed.
 *
 * <p>Reactor Netty's own "retry once" stays on ({@code HttpClient.disableRetry(false)}, its default).
 * It sends a request again only when the pooled connection it took was closed before anything of the
 * request was written (Reactor Netty 1.2: {@code HttpClientConnect}, "the request cannot be retried as
 * the headers/body were sent"), so it never sends a request twice to the platform; it only spares the
 * caller a failure for a connection the platform had closed while it was idle. A connection that
 * fails after the request was written fails the call, and whether the call is sent again is the
 * {@link RetryPolicy}'s decision alone. {@code TransportResendTest} holds both.
 */
public final class ReactorNettyHttpTransport implements HttpTransport, AutoCloseable {

    public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
    public static final Duration DEFAULT_RESPONSE_TIMEOUT = Duration.ofSeconds(30);

    private static final int MAX_CONNECTIONS = 100;
    private static final int MAX_PENDING_ACQUIRE = 500;
    private static final Duration PENDING_ACQUIRE_TIMEOUT = Duration.ofSeconds(45);
    private static final Duration MAX_IDLE_TIME = Duration.ofSeconds(30);
    private static final Duration MAX_LIFE_TIME = Duration.ofMinutes(5);

    private final ConnectionProvider connectionProvider;
    private final HttpClient httpClient;

    public ReactorNettyHttpTransport() {
        this(DEFAULT_CONNECT_TIMEOUT, DEFAULT_RESPONSE_TIMEOUT);
    }

    /**
     * @param responseTimeout the longest wait for the response after the request was sent
     */
    public ReactorNettyHttpTransport(Duration connectTimeout, Duration responseTimeout) {
        this.connectionProvider = ConnectionProvider.builder("commerce-http-pool")
            .maxConnections(MAX_CONNECTIONS)
            .pendingAcquireMaxCount(MAX_PENDING_ACQUIRE)
            .pendingAcquireTimeout(PENDING_ACQUIRE_TIMEOUT)
            .maxIdleTime(MAX_IDLE_TIME)
            .maxLifeTime(MAX_LIFE_TIME)
            .evictInBackground(Duration.ofSeconds(60))
            .build();
        this.httpClient = HttpClient.create(connectionProvider)
            .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, (int) connectTimeout.toMillis())
            .responseTimeout(responseTimeout)
            .compress(true)
            .followRedirect(true);
    }

    @Override
    public Mono<HttpResult> exchange(HttpCall call) {
        byte[] body = call.body();
        HttpClient.RequestSender sender = httpClient
            .headers(headers -> {
                call.headers().forEach((name, values) -> headers.set(name, (Iterable<?>) values));
                if (body != null) {
                    // A fixed length instead of chunked transfer encoding
                    headers.set(HttpHeaderNames.CONTENT_LENGTH, body.length);
                }
            })
            .request(HttpMethod.valueOf(call.method()))
            .uri(call.uri());
        HttpClient.ResponseReceiver<?> receiver = body != null
            ? sender.send((request, outbound) -> outbound.sendByteArray(Mono.just(body)))
            : sender;
        return receiver
            .responseSingle((response, content) -> content.asByteArray()
                .defaultIfEmpty(new byte[0])
                .map(bytes -> {
                    // Header names are case-insensitive; HTTP/2 delivers them in lower case
                    Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                    response.responseHeaders().forEach(header ->
                        headers.computeIfAbsent(header.getKey(), name -> new ArrayList<>()).add(header.getValue()));
                    return new HttpResult(response.status().code(), headers, bytes);
                }));
    }

    /** Closes the connection pool. */
    @Override
    public void close() {
        connectionProvider.dispose();
    }
}
