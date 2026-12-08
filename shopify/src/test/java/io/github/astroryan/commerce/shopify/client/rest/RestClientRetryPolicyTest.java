package io.github.astroryan.commerce.shopify.client.rest;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The retry policy of the REST client in virtual time: only an HTTP 429 is sent again, after
 * exactly the delay that Retry-After gives. No wall-clock time is measured.
 */
class RestClientRetryPolicyTest {

    private final AtomicInteger calls = new AtomicInteger();

    private static WebClientResponseException response(int status, String retryAfter) {
        HttpHeaders headers = new HttpHeaders();
        if (retryAfter != null) {
            headers.add("Retry-After", retryAfter);
        }
        return WebClientResponseException.create(status, "status " + status, headers, new byte[0], null);
    }

    private Supplier<Mono<String>> request(int failures, Throwable failure) {
        return () -> Mono.defer(() -> calls.incrementAndGet() <= failures ? Mono.<String>error(failure) : Mono.just("ok"))
            .retryWhen(RestClientImpl.rateLimitRetry());
    }

    private void assertRetriedAfter(Throwable failure, Duration delay) {
        calls.set(0);
        StepVerifier.withVirtualTime(request(1, failure))
            .expectSubscription()
            .expectNoEvent(delay.minusMillis(1))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("HTTP 429: sent again after the seconds of Retry-After, also when they are a decimal")
    void waitsForRetryAfter() {
        assertRetriedAfter(response(429, "0.3"), Duration.ofMillis(300));
        assertRetriedAfter(response(429, "2.0"), Duration.ofSeconds(2));
        assertRetriedAfter(response(429, "4"), Duration.ofSeconds(4));
    }

    @Test
    @DisplayName("HTTP 429 without a usable Retry-After: sent again after one second")
    void waitsOneSecondWithoutRetryAfter() {
        assertRetriedAfter(response(429, null), Duration.ofSeconds(1));
        assertRetriedAfter(response(429, "soon"), Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("A wait is never longer than 30 seconds")
    void delayIsCapped() {
        assertRetriedAfter(response(429, "600"), Duration.ofSeconds(30));
    }

    @Test
    @DisplayName("HTTP 429 that does not stop: the request and three retries, then the error")
    void givesUpAfterThreeRetries() {
        StepVerifier.withVirtualTime(request(10, response(429, "1")))
            .expectSubscription()
            .thenAwait(Duration.ofSeconds(10))
            .expectError(WebClientResponseException.TooManyRequests.class)
            .verify(Duration.ofSeconds(5));
        assertThat(calls.get()).isEqualTo(4);
    }

    @Test
    @DisplayName("Any other failure is not sent again: it is unknown whether Shopify processed the request")
    void otherFailuresAreNotRetried() {
        for (Throwable failure : new Throwable[] {
                response(500, null), response(502, "1"), response(503, null), response(404, null),
                new java.io.IOException("Connection reset by peer"),
                new java.util.concurrent.TimeoutException("read timeout")}) {
            calls.set(0);
            StepVerifier.withVirtualTime(request(1, failure))
                .expectSubscription()
                .expectErrorSatisfies(error -> assertThat(error).isSameAs(failure))
                .verify(Duration.ofSeconds(5));
            assertThat(calls.get()).as("sends after %s", failure).isEqualTo(1);
        }
    }
}
