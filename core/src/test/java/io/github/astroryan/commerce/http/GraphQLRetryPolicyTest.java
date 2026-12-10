package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.Map;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The retry policy of the call pipeline in virtual time, as a GraphQL client meets it: which
 * failures are sent again, for which kind of request, and after exactly which delay. No
 * wall-clock time is measured.
 *
 * A throttled answer in a 200 response (Shopify's THROTTLED) is modelled by a header that the
 * test's error decoder reads; how Shopify's real response is read is tested in the shopify module.
 */
class GraphQLRetryPolicyTest {

    private static final ReplaySafety REPLAY_SAFE = ReplaySafety.SAFE;
    private static final ReplaySafety NOT_REPLAY_SAFE = ReplaySafety.UNSAFE;
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "shop.example");
    private static final String THROTTLED_FOR_MS = "X-Test-Throttled-For-Ms";

    private StubTransport transport;

    // A request that fails the given number of times, then succeeds, under the policy
    private Supplier<Mono<String>> request(int failures, Object failure, ReplaySafety safety) {
        transport = StubTransport.failing(failures, failure);
        ApiCallExecutor executor = ApiCallExecutor.builder()
            .transport(transport)
            .authorizer((call, token) -> call)
            .errorDecoder(GraphQLRetryPolicyTest::decode)
            .build();
        HttpCall call = new HttpCall("POST", URI.create("https://shop.example/admin/api/2026-10/graphql.json"), Map.of(), new byte[0]);
        return () -> executor.execute(STORE, "graphql", call, safety).map(HttpResult::bodyText);
    }

    private static CommerceException decode(StoreRef store, HttpResult result) {
        String throttledFor = result.header(THROTTLED_FOR_MS);
        if (throttledFor != null) {
            return CommerceException.builder(ErrorKind.RATE_LIMITED, "Throttled").store(store).httpStatus(result.status())
                .retryAfter(Duration.ofMillis(Long.parseLong(throttledFor))).build();
        }
        return ErrorDecoder.BY_STATUS.decode(store, result);
    }

    private int calls() {
        return transport.calls.size();
    }

    private static HttpResult throttled(Duration delay) {
        return StubTransport.response(200, Map.of(THROTTLED_FOR_MS, String.valueOf(delay.toMillis())), "");
    }

    private static HttpResult tooManyRequests(Map<String, String> headers) {
        return StubTransport.response(429, headers, "");
    }

    // Asserts that the one retry happens exactly after the given delay: not one millisecond earlier
    private void assertRetriedAfter(Supplier<Mono<String>> request, Duration delay) {
        StepVerifier.withVirtualTime(request)
            .expectSubscription()
            .expectNoEvent(delay.minusMillis(1))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();
        assertThat(calls()).isEqualTo(2);
    }

    @Test
    @DisplayName("THROTTLED: every operation is sent again after the time the cost bucket needs")
    void throttledIsRetriedAfterItsDelay() {
        assertRetriedAfter(request(1, throttled(Duration.ofMillis(400)), NOT_REPLAY_SAFE), Duration.ofMillis(400));
    }

    @Test
    @DisplayName("HTTP 429: every operation is sent again after Retry-After, whatever the case of the header name")
    void tooManyRequestsIsRetriedAfterRetryAfter() {
        assertRetriedAfter(request(1, tooManyRequests(Map.of("Retry-After", "0.3")), NOT_REPLAY_SAFE), Duration.ofMillis(300));
        assertRetriedAfter(request(1, tooManyRequests(Map.of("retry-after", "2.0")), NOT_REPLAY_SAFE), Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("HTTP 429 without Retry-After: the waits are 1, 2 and 4 seconds")
    void backsOffExponentiallyWithoutRetryAfter() {
        StepVerifier.withVirtualTime(request(3, tooManyRequests(Map.of()), NOT_REPLAY_SAFE))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(999))
            .thenAwait(Duration.ofMillis(1))
            .then(() -> assertThat(calls()).isEqualTo(2))
            .expectNoEvent(Duration.ofMillis(1999))
            .thenAwait(Duration.ofMillis(1))
            .then(() -> assertThat(calls()).isEqualTo(3))
            .expectNoEvent(Duration.ofMillis(3999))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();
        assertThat(calls()).isEqualTo(4);
    }

    @Test
    @DisplayName("A wait beyond 30 seconds is not cut short: the request is not sent again")
    void aWaitBeyondTheLongestIsNotRetried() {
        assertRetriedAfter(request(1, tooManyRequests(Map.of("Retry-After", "30")), NOT_REPLAY_SAFE), Duration.ofSeconds(30));

        StepVerifier.withVirtualTime(request(1, tooManyRequests(Map.of("Retry-After", "120")), NOT_REPLAY_SAFE))
            .expectSubscription()
            .expectError(RateLimitedException.class)
            .verify(Duration.ofSeconds(5));
        assertThat(calls()).isEqualTo(1);
        assertThat(RetryPolicy.STANDARD.retryDelay(decode(STORE, throttled(Duration.ofMinutes(5))), NOT_REPLAY_SAFE, 0))
            .isEmpty();
    }

    @Test
    @DisplayName("HTTP 5xx: a replay-safe request is sent again after 1 second")
    void serverErrorIsRetriedForReplaySafeRequest() {
        assertRetriedAfter(request(1, StubTransport.response(502), REPLAY_SAFE), Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("HTTP 5xx: a request that is not replay-safe fails at once and is sent once")
    void serverErrorIsNotRetriedForUnsafeRequest() {
        for (int status : new int[] {500, 502, 503, 504}) {
            StepVerifier.withVirtualTime(request(1, StubTransport.response(status), NOT_REPLAY_SAFE))
                .expectSubscription()
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(CommerceException.class);
                    assertThat(((CommerceException) error).httpStatus()).isEqualTo(status);
                    assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.SERVER);
                })
                .verify(Duration.ofSeconds(5));
            assertThat(calls()).as("sends after HTTP %d", status).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("A timeout and other errors are not retried for any request, and a dropped connection not for a mutation without a key")
    void otherFailuresAreNotRetried() {
        for (ReplaySafety safety : ReplaySafety.values()) {
            // A dropped connection is sent again for a replay-safe request only (TransportRetryPolicyTest)
            Exception failure = safety == ReplaySafety.SAFE
                ? new java.util.concurrent.TimeoutException("read timeout") : new IOException("Connection reset by peer");
            StepVerifier.withVirtualTime(request(1, failure, safety))
                .expectSubscription()
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(CommerceException.class).hasCause(failure);
                    assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.TRANSPORT);
                    assertThat(((CommerceException) error).httpStatus()).isZero();
                })
                .verify(Duration.ofSeconds(5));
            assertThat(calls()).as("sends for a %s request", safety).isEqualTo(1);
        }

        CommerceException graphQlError = CommerceException.builder(ErrorKind.VALIDATION, "Field 'x' doesn't exist")
            .httpStatus(200).build();
        assertThat(RetryPolicy.STANDARD.retryDelay(graphQlError, REPLAY_SAFE, 0)).isEmpty();
        assertThat(RetryPolicy.STANDARD.retryDelay(decode(STORE, StubTransport.response(401)), REPLAY_SAFE, 0)).isEmpty();
    }

    @Test
    @DisplayName("After three retries the failure reaches the caller")
    void givesUpAfterThreeRetries() {
        StepVerifier.withVirtualTime(request(10, throttled(Duration.ofMillis(10)), REPLAY_SAFE))
            .expectSubscription()
            .thenAwait(Duration.ofSeconds(1))
            .expectError(RateLimitedException.class)
            .verify(Duration.ofSeconds(5));
        // The request and three retries
        assertThat(calls()).isEqualTo(4);
    }
}
