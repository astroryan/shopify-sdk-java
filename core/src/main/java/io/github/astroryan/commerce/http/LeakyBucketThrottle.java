package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.LongSupplier;

/**
 * A token bucket: {@code capacity} permits, restored at {@code refillRate} per second. A call
 * waits for its permit, but never longer than the maximum wait.
 *
 * A platform's throttle wraps or extends this class and corrects the bucket from what the
 * platform reports ({@link #updateFromHeaders}, {@link #updateFromThrottleStatus}).
 */
public class LeakyBucketThrottle implements Throttle {

    private static final Logger log = LoggerFactory.getLogger(LeakyBucketThrottle.class);

    private volatile int capacity;
    private volatile int refillRate; // tokens per second
    private final AtomicInteger tokens;
    private final AtomicLong lastRefill; // on the clock of nanoTime
    private final String name;
    private final Duration maxWait;
    private final LongSupplier nanoTime;

    /** How long {@link #acquire()} waits for a permit when no other limit is given. */
    public static final Duration DEFAULT_MAX_WAIT = Duration.ofMinutes(1);

    public LeakyBucketThrottle(String name, int capacity, int refillRate) {
        this(name, capacity, refillRate, DEFAULT_MAX_WAIT);
    }

    /**
     * @param maxWait the longest time {@link #acquire()} and {@link #acquire(int)} wait for a permit
     */
    public LeakyBucketThrottle(String name, int capacity, int refillRate, Duration maxWait) {
        this(name, capacity, refillRate, maxWait, System::nanoTime);
    }

    /**
     * @param nanoTime the clock the bucket restores permits and counts deadlines by: a time in nanoseconds
     *                 that never goes back, {@code System::nanoTime} in production. A test passes the clock
     *                 of its virtual-time scheduler, so that the waits ({@code Mono.delay}) and the bucket
     *                 follow the same time
     */
    public LeakyBucketThrottle(String name, int capacity, int refillRate, Duration maxWait, LongSupplier nanoTime) {
        this.name = name;
        this.capacity = capacity;
        this.refillRate = refillRate;
        this.maxWait = maxWait;
        this.nanoTime = nanoTime;
        this.tokens = new AtomicInteger(capacity);
        this.lastRefill = new AtomicLong(nanoTime.getAsLong());
    }

    /** One permit per call. */
    @Override
    public Mono<Void> acquire(HttpCall call) {
        return acquire(1);
    }

    /**
     * Attempts to acquire a token for request execution.
     *
     * @return Mono that completes when a token is acquired
     */
    public Mono<Void> acquire() {
        return acquire(1);
    }

    /**
     * Attempts to acquire multiple tokens for request execution, waiting no longer than the
     * maximum wait of this throttle.
     *
     * @param requestedTokens number of tokens to acquire
     * @return Mono that completes when tokens are acquired, or fails with
     *         {@code RateLimitedException} (see {@link #acquire(int, Duration)})
     */
    public Mono<Void> acquire(int requestedTokens) {
        return acquire(requestedTokens, maxWait);
    }

    /**
     * Attempts to acquire multiple tokens for request execution.
     *
     * @param requestedTokens number of tokens to acquire
     * @param maxWait the longest time to wait, counted from the subscription
     * @return Mono that completes when tokens are acquired. It fails with
     *         {@code RateLimitedException} at once when the request is larger than the
     *         bucket capacity (also when the capacity is lowered while the request waits), and
     *         as soon as the tokens cannot be available before the deadline.
     */
    public Mono<Void> acquire(int requestedTokens, Duration maxWait) {
        return Mono.defer(() -> acquireBefore(requestedTokens, nanoTime.getAsLong() + maxWait.toNanos(), maxWait));
    }

    private Mono<Void> acquireBefore(int requestedTokens, long deadlineNanos, Duration maxWait) {
        return Mono.defer(() -> {
            // Read on every attempt: a throttle update can lower the capacity while the request waits
            int currentCapacity = capacity;
            if (requestedTokens > currentCapacity) {
                return Mono.error(rateLimited(String.format(
                    "Rate limiter '%s' can never grant %d tokens: the bucket capacity is %d",
                    name, requestedTokens, currentCapacity)));
            }

            refillTokens();

            int currentTokens = tokens.get();
            if (currentTokens >= requestedTokens) {
                if (tokens.compareAndSet(currentTokens, currentTokens - requestedTokens)) {
                    log.debug("Rate limiter '{}' acquired {} tokens, {} remaining",
                        name, requestedTokens, tokens.get());
                    return Mono.empty();
                }
                // Retry if CAS failed
                return acquireBefore(requestedTokens, deadlineNanos, maxWait);
            }

            // Not enough tokens, calculate wait time
            long waitTimeMs = Math.max(1, calculateWaitTime(requestedTokens));
            long remainingMs = (deadlineNanos - nanoTime.getAsLong()) / 1_000_000;
            if (waitTimeMs > remainingMs) {
                return Mono.error(rateLimited(String.format(
                    "Rate limiter '%s' could not grant %d tokens within %d ms: %d available, %d/s restored",
                    name, requestedTokens, maxWait.toMillis(), currentTokens, refillRate)));
            }

            log.debug("Rate limiter '{}' delaying request by {}ms, current tokens: {}, requested: {}",
                name, waitTimeMs, currentTokens, requestedTokens);

            return Mono.delay(Duration.ofMillis(waitTimeMs))
                .then(acquireBefore(requestedTokens, deadlineNanos, maxWait));
        });
    }

    private static CommerceException rateLimited(String message) {
        return CommerceException.builder(ErrorKind.RATE_LIMITED, message).build();
    }

    /**
     * Attempts to acquire a token without waiting.
     *
     * @return true if token was acquired, false otherwise
     */
    public boolean tryAcquire() {
        return tryAcquire(1);
    }

    /**
     * Attempts to acquire multiple tokens without waiting.
     *
     * @param requestedTokens number of tokens to acquire
     * @return true if tokens were acquired, false otherwise
     */
    public boolean tryAcquire(int requestedTokens) {
        refillTokens();

        int currentTokens = tokens.get();
        if (currentTokens >= requestedTokens) {
            return tokens.compareAndSet(currentTokens, currentTokens - requestedTokens);
        }

        return false;
    }

    /**
     * Gets the current number of available tokens.
     */
    public int getAvailableTokens() {
        refillTokens();
        return tokens.get();
    }

    /**
     * Gets the maximum capacity of the bucket.
     */
    public int getCapacity() {
        return capacity;
    }

    /**
     * Gets the refill rate (tokens per second).
     */
    public int getRefillRate() {
        return refillRate;
    }

    /**
     * Gets the name of this throttle.
     */
    public String getName() {
        return name;
    }

    /**
     * Resets the throttle to full capacity.
     */
    public void reset() {
        tokens.set(capacity);
        lastRefill.set(nanoTime.getAsLong());
        log.debug("Rate limiter '{}' reset to full capacity", name);
    }

    /**
     * Updates the bucket from a platform's call-limit header (used and maximum calls).
     */
    public void updateFromHeaders(int remainingRequests, int maxRequests) {
        if (remainingRequests >= 0 && maxRequests > 0) {
            // Update tokens based on actual API response
            int newTokens = Math.min(remainingRequests, capacity);
            tokens.set(newTokens);

            log.debug("Rate limiter '{}' updated from headers: {} remaining of {} max, set to {} tokens",
                name, remainingRequests, maxRequests, newTokens);
        }
    }

    /**
     * Updates the bucket from a throttle status that names the bucket size and the restore rate,
     * as Shopify's GraphQL responses do ({@code extensions.cost.throttleStatus}). Both depend on
     * the shop's plan, so they are taken from the platform.
     */
    public void updateFromThrottleStatus(int currentlyAvailable, int maximumAvailable, int restoreRate) {
        if (currentlyAvailable >= 0 && maximumAvailable > 0 && restoreRate > 0) {
            capacity = maximumAvailable;
            refillRate = restoreRate;
            tokens.set(Math.min(currentlyAvailable, maximumAvailable));
            lastRefill.set(nanoTime.getAsLong());

            log.debug("Rate limiter '{}' updated from throttle status: {} of {} available, restoring {}/s",
                name, currentlyAvailable, maximumAvailable, restoreRate);
        }
    }

    /**
     * Refills tokens based on elapsed time.
     */
    private void refillTokens() {
        long now = nanoTime.getAsLong();
        long lastRefillTime = lastRefill.get();
        long elapsedMs = (now - lastRefillTime) / 1_000_000;

        if (elapsedMs > 0) {
            // Calculate tokens to add based on elapsed time
            long tokensToAdd = (elapsedMs * refillRate) / 1000;

            if (tokensToAdd > 0) {
                int currentTokens = tokens.get();
                int newTokens = Math.min(capacity, currentTokens + (int) tokensToAdd);

                if (tokens.compareAndSet(currentTokens, newTokens)) {
                    lastRefill.set(now);

                    if (newTokens != currentTokens) {
                        log.trace("Rate limiter '{}' refilled {} tokens ({}->{})",
                            name, tokensToAdd, currentTokens, newTokens);
                    }
                }
            }
        }
    }

    /**
     * Calculates how long to wait for the requested tokens to become available.
     */
    private long calculateWaitTime(int requestedTokens) {
        int currentTokens = tokens.get();
        int tokensNeeded = requestedTokens - currentTokens;

        if (tokensNeeded <= 0) {
            return 0;
        }

        // Time to wait for tokens to be refilled
        return (tokensNeeded * 1000L) / refillRate;
    }

    /**
     * Gets a summary of the current state.
     */
    public State getState() {
        refillTokens();
        // The bucket counts on a clock without a date: the time of day is this moment less the time since the refill
        return new State(name, tokens.get(), capacity, refillRate,
            Instant.now().minusNanos(nanoTime.getAsLong() - lastRefill.get()));
    }

    /** A snapshot of a bucket. */
    public static final class State {
        private final String name;
        private final int availableTokens;
        private final int capacity;
        private final int refillRate;
        private final Instant lastRefill;

        State(String name, int availableTokens, int capacity, int refillRate, Instant lastRefill) {
            this.name = name;
            this.availableTokens = availableTokens;
            this.capacity = capacity;
            this.refillRate = refillRate;
            this.lastRefill = lastRefill;
        }

        public String getName() {
            return name;
        }

        public int getAvailableTokens() {
            return availableTokens;
        }

        public int getCapacity() {
            return capacity;
        }

        public int getRefillRate() {
            return refillRate;
        }

        public Instant getLastRefill() {
            return lastRefill;
        }

        public double getUtilizationPercentage() {
            return (double) (capacity - availableTokens) / capacity * 100;
        }
    }
}
