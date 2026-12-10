package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.RateLimitedException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;
import reactor.test.scheduler.VirtualTimeScheduler;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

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
    @DisplayName("Should restore the permits of an elapsed second once, however many threads look at the bucket")
    void restoresElapsedTimeOnceUnderConcurrency() throws Exception {
        // 10 permits per second on a clock the test moves; the bucket starts empty and is large
        // enough never to be full, so every permit restored twice shows in the count
        int rounds = 3000;
        int threads = 8;
        AtomicLong clock = new AtomicLong();
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 10 * rounds * 4, 10,
            LeakyBucketThrottle.DEFAULT_MAX_WAIT, clock::get);
        assertThat(limiter.tryAcquire(10 * rounds * 4)).isTrue();

        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            for (int round = 0; round < rounds; round++) {
                clock.addAndGet(Duration.ofSeconds(1).toNanos());
                CyclicBarrier start = new CyclicBarrier(threads);
                List<Future<?>> lookers = new ArrayList<>();
                for (int thread = 0; thread < threads; thread++) {
                    lookers.add(pool.submit(() -> {
                        start.await();
                        return limiter.getAvailableTokens();
                    }));
                }
                for (Future<?> looker : lookers) {
                    looker.get(10, TimeUnit.SECONDS);
                }
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(limiter.getAvailableTokens()).isEqualTo(10 * rounds);
    }

    // For the ledger row "Should handle concurrent REST requests" of the Shopify tests, which named this class
    // as the replacement before it held any concurrent test
    @Test
    @DisplayName("Should grant exactly the permits of the bucket to threads that take them at the same time")
    void grantsEachPermitOnceUnderConcurrency() throws Exception {
        int threads = 8;
        AtomicLong clock = new AtomicLong();
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 1000, 1, LeakyBucketThrottle.DEFAULT_MAX_WAIT, clock::get);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CyclicBarrier start = new CyclicBarrier(threads);
        try {
            List<Future<Integer>> takers = new ArrayList<>();
            for (int thread = 0; thread < threads; thread++) {
                takers.add(pool.submit(() -> {
                    start.await();
                    int granted = 0;
                    // More attempts than there are permits; the clock stands still, so nothing is restored
                    for (int attempt = 0; attempt < 400; attempt++) {
                        granted += limiter.tryAcquire() ? 1 : 0;
                    }
                    return granted;
                }));
            }
            int granted = 0;
            for (Future<Integer> taker : takers) {
                granted += taker.get(10, TimeUnit.SECONDS);
            }
            assertThat(granted).isEqualTo(1000);
        } finally {
            pool.shutdownNow();
        }
        assertThat(limiter.getAvailableTokens()).isZero();
    }

    @Test
    @DisplayName("Should refuse a bucket or a request that makes no sense, at the call")
    void rejectsInvalidArguments() {
        assertThatThrownBy(() -> new LeakyBucketThrottle("test", 0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LeakyBucketThrottle("test", 10, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LeakyBucketThrottle("test", 10, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new LeakyBucketThrottle("test", 10, 1, Duration.ofSeconds(-1)))
            .isInstanceOf(IllegalArgumentException.class);

        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 10, 1);
        assertThatThrownBy(() -> limiter.acquire(0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> limiter.acquire(-1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> limiter.acquire(1, Duration.ofSeconds(-1))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> limiter.tryAcquire(0)).isInstanceOf(IllegalArgumentException.class);
        // A negative request would have added permits
        assertThatThrownBy(() -> limiter.tryAcquire(-5)).isInstanceOf(IllegalArgumentException.class);
        assertThat(limiter.getAvailableTokens()).isEqualTo(10);

        // A status the platform could not have meant changes nothing
        limiter.updateFromThrottleStatus(5, 20, 0);
        limiter.updateFromThrottleStatus(5, 0, 2);
        limiter.updateFromThrottleStatus(-1, 20, 2);
        assertThat(limiter.getCapacity()).isEqualTo(10);
        assertThat(limiter.getRefillRate()).isEqualTo(1);
    }

    // Re-review of 2026-12-10: the header's level was stored with the time of the acquisition, so the next
    // acquire restored the seconds the request had taken on top of a level that already counted them
    @Test
    @DisplayName("Should count the time from the header's arrival once the platform has reported its level")
    void theLevelOfAHeaderIsTheLevelAtItsArrival() {
        AtomicLong clock = new AtomicLong();
        LeakyBucketThrottle limiter = new LeakyBucketThrottle("test", 40, 2, LeakyBucketThrottle.DEFAULT_MAX_WAIT, clock::get);
        assertThat(limiter.tryAcquire()).isTrue();

        // The request takes five seconds, and its response says that nothing is left
        clock.addAndGet(Duration.ofSeconds(5).toNanos());
        limiter.updateFromHeaders(0, 40);

        assertThat(limiter.getAvailableTokens()).isZero();
        assertThat(limiter.tryAcquire()).isFalse();
        // Permits come back at the bucket's rate from the moment of the header
        clock.addAndGet(Duration.ofMillis(400).toNanos());
        assertThat(limiter.tryAcquire()).isFalse();
        clock.addAndGet(Duration.ofMillis(100).toNanos());
        assertThat(limiter.getAvailableTokens()).isEqualTo(1);
        clock.addAndGet(Duration.ofSeconds(2).toNanos());
        assertThat(limiter.getAvailableTokens()).isEqualTo(5);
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
