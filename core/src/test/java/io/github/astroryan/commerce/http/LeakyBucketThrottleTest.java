package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.RateLimitedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;
import reactor.test.scheduler.VirtualTimeScheduler;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * A permit that can never be granted, or not before the deadline, must fail with a clear
 * exception and must not wait forever. Where a test is about how long the bucket waits, the bucket
 * counts on the clock of a virtual-time scheduler: no test measures the time of the machine.
 */
class LeakyBucketThrottleTest {

    private static final Duration TEST_TIMEOUT = Duration.ofSeconds(10);

    @Test
    @DisplayName("Should reject at once a request that is larger than the bucket capacity")
    void rejectsRequestAboveCapacity() {
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 100, 50);

        StepVerifier.create(limiter.acquire(101))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(RateLimitedException.class)
                .hasMessageContaining("can never grant 101 tokens")
                .hasMessageContaining("capacity is 100"))
            .verify(TEST_TIMEOUT);

        // Nothing was taken, and a request of exactly the capacity is still served
        assertThat(limiter.getAvailableTokens()).isEqualTo(100);
        StepVerifier.create(limiter.acquire(100)).expectComplete().verify(TEST_TIMEOUT);
    }

    @Test
    @DisplayName("Should fail when the permit cannot be available before the deadline")
    void failsWhenDeadlineCannotBeMet() {
        // 1 token per second: 5 tokens need 5 seconds, the request allows 200 ms
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 10, 1);
        assertThat(limiter.tryAcquire(10)).isTrue();

        StepVerifier.create(limiter.acquire(5, Duration.ofMillis(200)))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(RateLimitedException.class)
                .hasMessageContaining("could not grant 5 tokens within 200 ms"))
            .verify(TEST_TIMEOUT);
    }

    @Test
    @DisplayName("Should use the maximum wait of the limiter when the request gives none")
    void usesMaxWaitOfLimiter() {
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 10, 1, Duration.ofMillis(100));
        assertThat(limiter.tryAcquire(10)).isTrue();

        StepVerifier.create(limiter.acquire())
            .expectError(RateLimitedException.class)
            .verify(TEST_TIMEOUT);
        StepVerifier.create(limiter.acquire(3))
            .expectError(RateLimitedException.class)
            .verify(TEST_TIMEOUT);
    }

    @Test
    @DisplayName("Should wait for a permit that fits into the deadline")
    void waitsForPermitWithinDeadline() {
        // 100 tokens per second: 20 tokens need 200 ms. The bucket counts on the clock of the virtual time
        VirtualTimeScheduler time = VirtualTimeScheduler.create();
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 100, 100, LeakyBucketThrottle.DEFAULT_MAX_WAIT,
            () -> time.now(TimeUnit.NANOSECONDS));
        assertThat(limiter.tryAcquire(100)).isTrue();

        StepVerifier.withVirtualTime(() -> limiter.acquire(20, Duration.ofSeconds(5)), () -> time, Long.MAX_VALUE)
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(199))
            .thenAwait(Duration.ofMillis(1))
            .expectComplete()
            .verify(TEST_TIMEOUT);
    }

    @Test
    @DisplayName("Should reject a waiting request when a throttle update lowers the capacity below it")
    void rejectsWaitingRequestWhenCapacityIsLowered() throws Exception {
        // 100 tokens per second: 50 tokens need about 500 ms
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 100, 100);
        assertThat(limiter.tryAcquire(100)).isTrue();

        CompletableFuture<Void> waiting = limiter.acquire(50, Duration.ofSeconds(30)).toFuture();
        assertThat(waiting).isNotDone();
        // Shopify reports a smaller bucket while the request waits
        limiter.updateFromThrottleStatus(0, 40, 100);

        assertThatThrownBy(() -> waiting.get(10, TimeUnit.SECONDS))
            .isInstanceOf(ExecutionException.class)
            .cause()
            .isInstanceOf(RateLimitedException.class)
            .hasMessageContaining("can never grant 50 tokens")
            .hasMessageContaining("capacity is 40");
    }

    @Test
    @DisplayName("Should fail at the deadline when a throttle update empties the bucket while a request waits")
    void failsAtDeadlineWhenBucketIsEmptiedWhileWaiting() {
        // 10 tokens per second: 10 tokens need one second, and the request allows 1050 ms
        VirtualTimeScheduler time = VirtualTimeScheduler.create();
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 10, 10, LeakyBucketThrottle.DEFAULT_MAX_WAIT,
            () -> time.now(TimeUnit.NANOSECONDS));
        assertThat(limiter.tryAcquire(10)).isTrue();

        StepVerifier.withVirtualTime(() -> limiter.acquire(10, Duration.ofMillis(1050)), () -> time, Long.MAX_VALUE)
            .expectSubscription()
            .thenAwait(Duration.ofMillis(500))
            // The bucket is emptied half way: when the first wait ends it holds 5 tokens, and
            // the other 5 need longer than the 50 ms that are left
            .then(() -> limiter.updateFromThrottleStatus(0, 10, 10))
            .expectNoEvent(Duration.ofMillis(499))
            .thenAwait(Duration.ofMillis(1))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(RateLimitedException.class)
                .hasMessageContaining("could not grant 10 tokens within 1050 ms"))
            .verify(TEST_TIMEOUT);
    }
}
