package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.netty.channel.ChannelOption;
import io.netty.handler.codec.http.HttpHeaderNames;
import io.netty.handler.codec.http.HttpMethod;
import reactor.core.publisher.Mono;
import reactor.netty.http.client.HttpClient;
import reactor.netty.resources.ConnectionProvider;

import java.io.ByteArrayOutputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The transport of the SDK: one Reactor Netty client with one connection pool, shared by all
 * platforms and stores. Responses are decompressed.
 *
 * <p><b>It sends every request exactly once.</b> No redirect is followed: a 3xx response is returned
 * as it is, so a request with credentials never goes to another address than the one the SDK built
 * ({@link ApiCallExecutor} fails such a call). Reactor Netty's own "retry once" is off
 * ({@code HttpClient.disableRetry(true)}): whether a call is sent again after a connection failure
 * is the {@link RetryPolicy}'s decision alone, which does it for a {@link ReplaySafety#SAFE} call
 * whose connection was dropped. {@code TransportResendTest} holds both.
 *
 * <p>A response body is read whole into memory, after decompression, up to a limit
 * ({@link #DEFAULT_MAX_RESPONSE_BYTES} unless the constructor names another). A longer body fails
 * the exchange with kind {@code TRANSPORT} and closes the connection.
 */
public final class ReactorNettyHttpTransport implements HttpTransport, AutoCloseable {

    public static final Duration DEFAULT_CONNECT_TIMEOUT = Duration.ofSeconds(10);
    public static final Duration DEFAULT_RESPONSE_TIMEOUT = Duration.ofSeconds(30);
    /** 64 MiB: far above any API response of the four platforms, and a bound for a download. */
    public static final long DEFAULT_MAX_RESPONSE_BYTES = 64L * 1024 * 1024;

    private static final int MAX_CONNECTIONS = 100;
    private static final int MAX_PENDING_ACQUIRE = 500;
    private static final Duration PENDING_ACQUIRE_TIMEOUT = Duration.ofSeconds(45);
    private static final Duration MAX_IDLE_TIME = Duration.ofSeconds(30);
    private static final Duration MAX_LIFE_TIME = Duration.ofMinutes(5);

    private final ConnectionProvider connectionProvider;
    private final HttpClient httpClient;
    private final long maxResponseBytes;

    public ReactorNettyHttpTransport() {
        this(DEFAULT_CONNECT_TIMEOUT, DEFAULT_RESPONSE_TIMEOUT);
    }

    /**
     * @param responseTimeout the longest wait for the response after the request was sent
     */
    public ReactorNettyHttpTransport(Duration connectTimeout, Duration responseTimeout) {
        this(connectTimeout, responseTimeout, DEFAULT_MAX_RESPONSE_BYTES);
    }

    /**
     * @param responseTimeout  the longest wait for the response after the request was sent
     * @param maxResponseBytes the longest response body that is read, counted after decompression
     */
    public ReactorNettyHttpTransport(Duration connectTimeout, Duration responseTimeout, long maxResponseBytes) {
        if (maxResponseBytes <= 0) {
            throw new IllegalArgumentException("maxResponseBytes must be positive: " + maxResponseBytes);
        }
        this.maxResponseBytes = maxResponseBytes;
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
            .followRedirect(false)
            .disableRetry(true);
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
            .response((response, content) -> {
                // Collected chunk by chunk, so that a body over the limit is given up before it is in memory
                ByteArrayOutputStream collected = new ByteArrayOutputStream();
                return content.asByteArray()
                    .doOnNext(chunk -> {
                        if (collected.size() + (long) chunk.length > maxResponseBytes) {
                            throw CommerceException.builder(ErrorKind.TRANSPORT, "The response of "
                                + call.uri().getHost() + " is longer than the limit of " + maxResponseBytes + " bytes")
                                .httpStatus(response.status().code())
                                .build();
                        }
                        collected.write(chunk, 0, chunk.length);
                    })
                    .then(Mono.fromSupplier(() -> {
                        // Header names are case-insensitive; HTTP/2 delivers them in lower case
                        Map<String, List<String>> headers = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
                        response.responseHeaders().forEach(header ->
                            headers.computeIfAbsent(header.getKey(), name -> new ArrayList<>()).add(header.getValue()));
                        return new HttpResult(response.status().code(), headers, collected.toByteArray());
                    }));
            })
            .single();
    }

    /** Closes the connection pool. */
    @Override
    public void close() {
        connectionProvider.dispose();
    }
}
