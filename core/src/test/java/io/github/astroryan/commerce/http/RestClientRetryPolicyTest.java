package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.RateLimitedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The retry policy of the call pipeline in virtual time, as a REST client meets it. For a write
 * only an HTTP 429 is sent again, after exactly the delay that Retry-After gives; a read is also
 * sent again after an HTTP 5xx and after a dropped connection. No wall-clock time is measured.
 */
class RestClientRetryPolicyTest {

    private static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "shop.example");

    private StubTransport transport;

    private static HttpResult response(int status, String retryAfter) {
        return StubTransport.response(status, retryAfter != null ? Map.of("Retry-After", retryAfter) : Map.of(), "");
    }

    private Supplier<Mono<String>> request(String method, int failures, Object failure) {
        transport = StubTransport.failing(failures, failure);
        ApiCallExecutor executor = ApiCallExecutor.builder()
            .transport(transport)
            .authorizer((call, token) -> call)
            .build();
        HttpCall call = new HttpCall(method, URI.create("https://shop.example/admin/api/2026-10/orders.json"), Map.of(), null);
        return () -> executor.execute(STORE, "orders", call, ReplaySafety.ofHttpMethod(method)).map(HttpResult::bodyText);
    }

    private void assertRetriedAfter(String method, Object failure, Duration delay) {
        StepVerifier.withVirtualTime(request(method, 1, failure))
            .expectSubscription()
            .expectNoEvent(delay.minusMillis(1))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();
        assertThat(transport.calls).hasSize(2);
    }

    @Test
    @DisplayName("HTTP 429: sent again after the seconds of Retry-After, also when they are a decimal")
    void waitsForRetryAfter() {
        assertRetriedAfter("POST", response(429, "0.3"), Duration.ofMillis(300));
        assertRetriedAfter("POST", response(429, "2.0"), Duration.ofSeconds(2));
        assertRetriedAfter("POST", response(429, "4"), Duration.ofSeconds(4));
    }

    @Test
    @DisplayName("HTTP 429 without a usable Retry-After: sent again after one second")
    void waitsOneSecondWithoutRetryAfter() {
        assertRetriedAfter("POST", response(429, null), Duration.ofSeconds(1));
        assertRetriedAfter("POST", response(429, "soon"), Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("HTTP 429 with a Retry-After of up to 30 seconds: sent again after exactly that wait")
    void waitsUpToTheLongestWait() {
        assertRetriedAfter("POST", response(429, "30"), Duration.ofSeconds(30));
    }

    @Test
    @DisplayName("HTTP 429 with a Retry-After beyond 30 seconds: not sent again, and never earlier than the platform asks")
    void aWaitBeyondTheLongestIsNotCutShort() {
        for (String method : new String[] {"POST", "GET"}) {
            StepVerifier.withVirtualTime(request(method, 1, response(429, "600")))
                .expectSubscription()
                // The caller gets the wait and decides; a resend after 30 seconds would reach a platform that still blocks
                .expectErrorSatisfies(error -> assertThat(((RateLimitedException) error).retryAfter())
                    .isEqualTo(Duration.ofSeconds(600)))
                .verify(Duration.ofSeconds(5));
            assertThat(transport.calls).as("sends of a %s", method).hasSize(1);
        }
    }

    @Test
    @DisplayName("HTTP 429 that does not stop: the request and three retries, then the error")
    void givesUpAfterThreeRetries() {
        StepVerifier.withVirtualTime(request("POST", 10, response(429, "1")))
            .expectSubscription()
            .thenAwait(Duration.ofSeconds(10))
            .expectError(RateLimitedException.class)
            .verify(Duration.ofSeconds(5));
        assertThat(transport.calls).hasSize(4);
    }

    @Test
    @DisplayName("Any other failure of a write is not sent again: it is unknown whether the platform processed the request")
    void otherFailuresAreNotRetried() {
        for (int status : new int[] {500, 502, 503, 404}) {
            StepVerifier.withVirtualTime(request("POST", 1, response(status, status == 502 ? "1" : null)))
                .expectSubscription()
                .expectErrorSatisfies(error -> assertThat(((CommerceException) error).httpStatus()).isEqualTo(status))
                .verify(Duration.ofSeconds(5));
            assertThat(transport.calls).as("sends after HTTP %d", status).hasSize(1);
        }
        for (Throwable failure : new Throwable[] {
                new java.io.IOException("Connection reset by peer"),
                new java.util.concurrent.TimeoutException("read timeout")}) {
            StepVerifier.withVirtualTime(request("POST", 1, failure))
                .expectSubscription()
                // The failure itself reaches the caller, as the cause of the SDK's exception
                .expectErrorSatisfies(error -> assertThat(error.getCause()).isSameAs(failure))
                .verify(Duration.ofSeconds(5));
            assertThat(transport.calls).as("sends after %s", failure).hasSize(1);
        }
    }

    @Test
    @DisplayName("HTTP 5xx: a GET is sent again after one second, then two")
    void serverErrorIsRetriedForRead() {
        assertRetriedAfter("GET", response(503, null), Duration.ofSeconds(1));

        StepVerifier.withVirtualTime(request("GET", 2, response(500, null)))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(2999))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();
        assertThat(transport.calls).hasSize(3);
    }

    @Test
    @DisplayName("A dropped connection: a GET is sent again after one second, because the transport has no retry of its own")
    void droppedConnectionIsRetriedForRead() {
        assertRetriedAfter("GET", new java.io.IOException("Connection reset by peer"), Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("A timeout or a refused connection of a GET is not sent again, and neither is a 4xx")
    void readIsNotRetriedWithoutServerError() {
        for (Object failure : new Object[] {
                new java.net.ConnectException("Connection refused"),
                new java.util.concurrent.TimeoutException("read timeout"),
                response(404, null), response(400, null)}) {
            StepVerifier.withVirtualTime(request("GET", 1, failure))
                .expectSubscription()
                .expectError(CommerceException.class)
                .verify(Duration.ofSeconds(5));
            assertThat(transport.calls).as("sends after %s", failure).hasSize(1);
        }
    }
}
