package com.shopify.sdk.retry;

import com.shopify.sdk.exception.ShopifyHttpException;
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

        // When
        Duration elapsed = StepVerifier.create(retryService.withRetry(failingFirst(calls, rateLimited)))
            .expectNext("ok")
            .verifyComplete();

        // Then
        assertThat(calls.get()).isEqualTo(2);
        assertThat(elapsed).isBetween(Duration.ofMillis(250), Duration.ofSeconds(5));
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
