package io.github.astroryan.commerce.shopify.client.graphql;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import io.github.astroryan.commerce.shopify.exception.ShopifyHttpException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The retry policy of the GraphQL client in virtual time: which failures are sent again, for
 * which kind of request, and after exactly which delay. No wall-clock time is measured.
 */
class GraphQLRetryPolicyTest {

    private static final boolean REPLAY_SAFE = true;
    private static final boolean NOT_REPLAY_SAFE = false;

    private final AtomicInteger calls = new AtomicInteger();

    // A request that fails the given number of times, then succeeds, under the policy
    private Supplier<Mono<String>> request(int failures, Throwable failure, boolean replaySafe) {
        return () -> Mono.defer(() -> calls.incrementAndGet() <= failures ? Mono.<String>error(failure) : Mono.just("ok"))
            .retryWhen(GraphQLRetryPolicy.retrySpec(replaySafe));
    }

    private static GraphQLRetryPolicy.ThrottledException throttled(Duration delay) {
        return new GraphQLRetryPolicy.ThrottledException(delay, new ShopifyGraphQLException("Throttled", List.of()));
    }

    private static ShopifyHttpException tooManyRequests(Map<String, String> headers) {
        return new ShopifyHttpException(429, "Rate limited", null, headers);
    }

    // Asserts that the one retry happens exactly after the given delay: not one millisecond earlier
    private void assertRetriedAfter(Supplier<Mono<String>> request, Duration delay) {
        StepVerifier.withVirtualTime(request)
            .expectSubscription()
            .expectNoEvent(delay.minusMillis(1))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("THROTTLED: every operation is sent again after the time the cost bucket needs")
    void throttledIsRetriedAfterItsDelay() {
        assertRetriedAfter(request(1, throttled(Duration.ofMillis(400)), NOT_REPLAY_SAFE), Duration.ofMillis(400));
    }

    @Test
    @DisplayName("THROTTLED: the delay is (requested - available) / restoreRate, or one second without cost data")
    void throttleDelayComesFromCostExtension() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        GraphQLResponse withCost = mapper.readValue("""
            {"errors":[{"message":"Throttled","extensions":{"code":"THROTTLED"}}],
             "extensions":{"cost":{"requestedQueryCost":100,"actualQueryCost":null,
               "throttleStatus":{"maximumAvailable":2000.0,"currentlyAvailable":60,"restoreRate":100.0}}}}
            """, GraphQLResponse.class);
        GraphQLResponse withoutCost = mapper.readValue(
            "{\"errors\":[{\"message\":\"Throttled\",\"extensions\":{\"code\":\"THROTTLED\"}}]}", GraphQLResponse.class);
        GraphQLResponse otherError = mapper.readValue(
            "{\"errors\":[{\"message\":\"Too expensive\",\"extensions\":{\"code\":\"MAX_COST_EXCEEDED\"}}]}", GraphQLResponse.class);

        assertThat(GraphQLRetryPolicy.isThrottled(withCost)).isTrue();
        assertThat(GraphQLRetryPolicy.throttleDelay(withCost)).isEqualTo(Duration.ofMillis(400));
        assertThat(GraphQLRetryPolicy.isThrottled(withoutCost)).isTrue();
        assertThat(GraphQLRetryPolicy.throttleDelay(withoutCost)).isEqualTo(Duration.ofSeconds(1));
        assertThat(GraphQLRetryPolicy.isThrottled(otherError)).isFalse();
    }

    @Test
    @DisplayName("HTTP 429: every operation is sent again after Retry-After, whatever the case of the header name")
    void tooManyRequestsIsRetriedAfterRetryAfter() {
        assertRetriedAfter(request(1, tooManyRequests(Map.of("Retry-After", "0.3")), NOT_REPLAY_SAFE), Duration.ofMillis(300));
        calls.set(0);
        assertRetriedAfter(request(1, tooManyRequests(Map.of("retry-after", "2.0")), NOT_REPLAY_SAFE), Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("HTTP 429 without Retry-After: the waits are 1, 2 and 4 seconds")
    void backsOffExponentiallyWithoutRetryAfter() {
        StepVerifier.withVirtualTime(request(3, tooManyRequests(Map.of()), NOT_REPLAY_SAFE))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(999))
            .thenAwait(Duration.ofMillis(1))
            .then(() -> assertThat(calls.get()).isEqualTo(2))
            .expectNoEvent(Duration.ofMillis(1999))
            .thenAwait(Duration.ofMillis(1))
            .then(() -> assertThat(calls.get()).isEqualTo(3))
            .expectNoEvent(Duration.ofMillis(3999))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();
        assertThat(calls.get()).isEqualTo(4);
    }

    @Test
    @DisplayName("A wait is never longer than 30 seconds")
    void delayIsCapped() {
        assertRetriedAfter(request(1, tooManyRequests(Map.of("Retry-After", "120")), NOT_REPLAY_SAFE), Duration.ofSeconds(30));
        assertThat(GraphQLRetryPolicy.retryDelay(throttled(Duration.ofMinutes(5)), 0)).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    @DisplayName("HTTP 5xx: a replay-safe request is sent again after 1 second")
    void serverErrorIsRetriedForReplaySafeRequest() {
        assertRetriedAfter(request(1, new ShopifyHttpException(502, "Server error"), REPLAY_SAFE), Duration.ofSeconds(1));
    }

    @Test
    @DisplayName("HTTP 5xx: a request that is not replay-safe fails at once and is sent once")
    void serverErrorIsNotRetriedForUnsafeRequest() {
        for (int status : new int[] {500, 502, 503, 504}) {
            calls.set(0);
            StepVerifier.withVirtualTime(request(1, new ShopifyHttpException(status, "Server error"), NOT_REPLAY_SAFE))
                .expectSubscription()
                .expectErrorSatisfies(error -> assertThat(error).isInstanceOf(ShopifyHttpException.class))
                .verify(Duration.ofSeconds(5));
            assertThat(calls.get()).as("sends after HTTP %d", status).isEqualTo(1);
        }
    }

    @Test
    @DisplayName("Connection failures and other errors are not retried for any request")
    void otherFailuresAreNotRetried() {
        Throwable connectionReset = new WebClientRequestException(
            new IOException("Connection reset by peer"), org.springframework.http.HttpMethod.POST,
            URI.create("https://shop.example/admin/api/2026-10/graphql.json"), org.springframework.http.HttpHeaders.EMPTY);

        assertThat(GraphQLRetryPolicy.shouldRetry(connectionReset, REPLAY_SAFE)).isFalse();
        assertThat(GraphQLRetryPolicy.shouldRetry(connectionReset, NOT_REPLAY_SAFE)).isFalse();
        assertThat(GraphQLRetryPolicy.shouldRetry(new ShopifyGraphQLException("Field 'x' doesn't exist", List.of()), REPLAY_SAFE)).isFalse();
        assertThat(GraphQLRetryPolicy.shouldRetry(new ShopifyHttpException(401, "Unauthorized"), REPLAY_SAFE)).isFalse();
    }

    @Test
    @DisplayName("After three retries the failure reaches the caller")
    void givesUpAfterThreeRetries() {
        StepVerifier.withVirtualTime(request(10, throttled(Duration.ofMillis(10)), REPLAY_SAFE))
            .expectSubscription()
            .thenAwait(Duration.ofSeconds(1))
            .expectError(GraphQLRetryPolicy.ThrottledException.class)
            .verify(Duration.ofSeconds(5));
        // The request and three retries
        assertThat(calls.get()).isEqualTo(4);
    }
}
