package io.github.astroryan.commerce.shopify.retry;

import io.github.astroryan.commerce.shopify.exception.ShopifyHttpException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class RetryServiceTest {

    private Mono<String> failingFirst(AtomicInteger calls, Throwable failure) {
        return Mono.defer(() -> calls.incrementAndGet() == 1 ? Mono.error(failure) : Mono.just("ok"));
    }

    @Test
    @DisplayName("Should wait for the Retry-After time of a rate limited request")
    void testRetryAfterHeaderDecidesDelay() {
        // Given - a base delay far longer than the header value
        RetryService retryService = new RetryService(RetryConfig.builder()
            .baseDelay(Duration.ofSeconds(20))
            .jitterPercentage(0)
            .build());
        AtomicInteger calls = new AtomicInteger();
        ShopifyHttpException rateLimited = new ShopifyHttpException(429, "Rate limited", null, Map.of("retry-after", "0.3"));

        // When / Then - in virtual time: the retry comes after exactly 300 ms, not after the base delay
        StepVerifier.withVirtualTime(() -> retryService.withRetry(failingFirst(calls, rateLimited)))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(299))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();

        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should never wait longer than the maximum delay when the backoff is saturated")
    void testJitterDoesNotExceedMaxDelay() {
        // Given - the base delay already equals the maximum, and the jitter may add up to 50 %
        Duration maxDelay = Duration.ofSeconds(10);
        RetryService retryService = new RetryService(RetryConfig.builder()
            .baseDelay(maxDelay)
            .maxDelay(maxDelay)
            .jitterPercentage(0.5)
            .build());
        ShopifyHttpException unavailable = new ShopifyHttpException(503, "Unavailable");

        // Then - whatever the random jitter is, for the first and for later attempts
        for (int i = 0; i < 2000; i++) {
            assertThat(retryService.calculateDelay(1 + i % 5, unavailable)).isLessThanOrEqualTo(maxDelay);
        }

        // and in virtual time: the retry of a saturated backoff comes after exactly the maximum
        AtomicInteger calls = new AtomicInteger();
        StepVerifier.withVirtualTime(() -> retryService.withRetry(failingFirst(calls, unavailable)))
            .expectSubscription()
            .expectNoEvent(maxDelay.minusMillis(1))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("ok")
            .verifyComplete();
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should add jitter below the maximum and cap an exponential delay at the maximum")
    void testJitterAndCapBelowSaturation() {
        RetryService retryService = new RetryService(RetryConfig.builder()
            .baseDelay(Duration.ofSeconds(1))
            .maxDelay(Duration.ofSeconds(10))
            .jitterPercentage(0.5)
            .build());
        ShopifyHttpException unavailable = new ShopifyHttpException(503, "Unavailable");

        for (int i = 0; i < 500; i++) {
            // Attempt 1: 1 s plus up to 50 %
            assertThat(retryService.calculateDelay(1, unavailable))
                .isBetween(Duration.ofSeconds(1), Duration.ofMillis(1500));
            // Attempt 4: 8 s plus up to 50 % would be 12 s; capped
            assertThat(retryService.calculateDelay(4, unavailable))
                .isBetween(Duration.ofSeconds(8), Duration.ofSeconds(10));
            // Attempt 6: 32 s, capped
            assertThat(retryService.calculateDelay(6, unavailable)).isEqualTo(Duration.ofSeconds(10));
        }
    }

    @Test
    @DisplayName("Should not retry a client error")
    void testClientErrorIsNotRetried() {
        // Given
        RetryService retryService = new RetryService(RetryConfig.builder().baseDelay(Duration.ofMillis(10)).build());
        AtomicInteger calls = new AtomicInteger();

        // When / Then
        StepVerifier.create(retryService.withRetry(failingFirst(calls, new ShopifyHttpException(404, "Not found"))))
            .expectError(ShopifyHttpException.class)
            .verify(Duration.ofSeconds(5));
        assertThat(calls.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should give up with the original error after the configured attempts")
    void testRetriesAreLimited() {
        // Given
        RetryService retryService = new RetryService(RetryConfig.builder()
            .maxAttempts(2)
            .baseDelay(Duration.ofMillis(10))
            .build());
        AtomicInteger calls = new AtomicInteger();
        Mono<String> alwaysFailing = Mono.defer(() -> {
            calls.incrementAndGet();
            return Mono.error(new ShopifyHttpException(503, "Unavailable"));
        });

        // When / Then
        StepVerifier.create(retryService.withRetry(alwaysFailing))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyHttpException.class)
                .hasMessage("Unavailable"))
            .verify(Duration.ofSeconds(5));
        assertThat(calls.get()).isEqualTo(3);
    }
}
