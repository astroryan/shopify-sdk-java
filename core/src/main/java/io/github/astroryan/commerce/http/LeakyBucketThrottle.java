package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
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
    // The permits and the time they were last restored change together, in one atomic step: with two
    // separate values, two callers could each add the permits of the same elapsed time
    private final AtomicReference<Level> level;
    private final String name;
    private final Duration maxWait;
    private final LongSupplier nanoTime;

    /** @param refilledAt on the clock of nanoTime */
    private record Level(int tokens, long refilledAt) {
    }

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
     * @throws IllegalArgumentException when the capacity or the refill rate is not positive, or the
     *                                  maximum wait is negative
     */
    public LeakyBucketThrottle(String name, int capacity, int refillRate, Duration maxWait, LongSupplier nanoTime) {
        if (capacity <= 0) {
            throw new IllegalArgumentException("The capacity of rate limiter '" + name + "' must be positive: " + capacity);
        }
        if (refillRate <= 0) {
            throw new IllegalArgumentException("The refill rate of rate limiter '" + name + "' must be positive: " + refillRate);
        }
        this.name = name;
        this.capacity = capacity;
        this.refillRate = refillRate;
        this.maxWait = requireWait(maxWait);
        this.nanoTime = Objects.requireNonNull(nanoTime, "nanoTime");
        this.level = new AtomicReference<>(new Level(capacity, nanoTime.getAsLong()));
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
     * @param requestedTokens number of tokens to acquire, at least one
     * @param maxWait the longest time to wait, counted from the subscription
     * @return Mono that completes when tokens are acquired. It fails with
     *         {@code RateLimitedException} at once when the request is larger than the
     *         bucket capacity (also when the capacity is lowered while the request waits), and
     *         as soon as the tokens cannot be available before the deadline.
     * @throws IllegalArgumentException at the call, for a request of less than one token or a negative wait
     */
    public Mono<Void> acquire(int requestedTokens, Duration maxWait) {
        requirePositive(requestedTokens);
        requireWait(maxWait);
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

            Level current = refill();
            if (current.tokens() >= requestedTokens) {
                if (level.compareAndSet(current, new Level(current.tokens() - requestedTokens, current.refilledAt()))) {
                    log.debug("Rate limiter '{}' acquired {} tokens, {} remaining",
                        name, requestedTokens, current.tokens() - requestedTokens);
                    return Mono.empty();
                }
                // Another caller changed the bucket in between
                return acquireBefore(requestedTokens, deadlineNanos, maxWait);
            }

            // Not enough tokens: the time until the missing ones are restored
            long waitTimeMs = Math.max(1, ((requestedTokens - current.tokens()) * 1000L) / refillRate);
            long remainingMs = (deadlineNanos - nanoTime.getAsLong()) / 1_000_000;
            if (waitTimeMs > remainingMs) {
                return Mono.error(rateLimited(String.format(
                    "Rate limiter '%s' could not grant %d tokens within %d ms: %d available, %d/s restored",
                    name, requestedTokens, maxWait.toMillis(), current.tokens(), refillRate)));
            }

            log.debug("Rate limiter '{}' delaying request by {}ms, current tokens: {}, requested: {}",
                name, waitTimeMs, current.tokens(), requestedTokens);

            return Mono.delay(Duration.ofMillis(waitTimeMs))
                .then(acquireBefore(requestedTokens, deadlineNanos, maxWait));
        });
    }

    private static CommerceException rateLimited(String message) {
        return CommerceException.builder(ErrorKind.RATE_LIMITED, message).build();
    }

    private static void requirePositive(int requestedTokens) {
        if (requestedTokens <= 0) {
            throw new IllegalArgumentException("At least one token must be requested: " + requestedTokens);
        }
    }

    private static Duration requireWait(Duration maxWait) {
        if (Objects.requireNonNull(maxWait, "maxWait").isNegative()) {
            throw new IllegalArgumentException("The maximum wait must not be negative: " + maxWait);
        }
        return maxWait;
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
     * @param requestedTokens number of tokens to acquire, at least one
     * @return true if tokens were acquired, false otherwise
     * @throws IllegalArgumentException for a request of less than one token
     */
    public boolean tryAcquire(int requestedTokens) {
        requirePositive(requestedTokens);
        while (true) {
            Level current = refill();
            if (current.tokens() < requestedTokens) {
                return false;
            }
            if (level.compareAndSet(current, new Level(current.tokens() - requestedTokens, current.refilledAt()))) {
                return true;
            }
        }
    }

    /**
     * Gets the current number of available tokens.
     */
    public int getAvailableTokens() {
        return refill().tokens();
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
        level.set(new Level(capacity, nanoTime.getAsLong()));
        log.debug("Rate limiter '{}' reset to full capacity", name);
    }

    /**
     * Updates the bucket from a platform's call-limit header (used and maximum calls). What the
     * platform reports is the level at this moment: restoring starts again from now, so the time a
     * request took is not restored on top of a level that already accounts for it.
     */
    public void updateFromHeaders(int remainingRequests, int maxRequests) {
        if (remainingRequests >= 0 && maxRequests > 0) {
            // Update tokens based on actual API response
            int newTokens = Math.min(remainingRequests, capacity);
            // The permits and the time of the observation in one step, as everywhere else
            level.set(new Level(newTokens, nanoTime.getAsLong()));

            log.debug("Rate limiter '{}' updated from headers: {} remaining of {} max, set to {} tokens",
                name, remainingRequests, maxRequests, newTokens);
        }
    }

    /**
     * Updates the bucket from a throttle status that names the bucket size and the restore rate,
     * as Shopify's GraphQL responses do ({@code extensions.cost.throttleStatus}). Both depend on
     * the shop's plan, so they are taken from the platform. A status with a size or a rate that is
     * not positive is ignored.
     */
    public void updateFromThrottleStatus(int currentlyAvailable, int maximumAvailable, int restoreRate) {
        if (currentlyAvailable >= 0 && maximumAvailable > 0 && restoreRate > 0) {
            capacity = maximumAvailable;
            refillRate = restoreRate;
            level.set(new Level(Math.min(currentlyAvailable, maximumAvailable), nanoTime.getAsLong()));

            log.debug("Rate limiter '{}' updated from throttle status: {} of {} available, restoring {}/s",
                name, currentlyAvailable, maximumAvailable, restoreRate);
        }
    }

    /**
     * Restores the permits of the time that has passed since the last restore, and returns the
     * bucket as it is then. The permits and the time are replaced together or not at all.
     */
    private Level refill() {
        while (true) {
            Level current = level.get();
            long now = nanoTime.getAsLong();
            long elapsedMs = (now - current.refilledAt()) / 1_000_000;
            long tokensToAdd = (elapsedMs * refillRate) / 1000;
            if (tokensToAdd <= 0) {
                return current;
            }
            Level refilled = new Level((int) Math.min(capacity, current.tokens() + tokensToAdd), now);
            if (level.compareAndSet(current, refilled)) {
                if (refilled.tokens() != current.tokens()) {
                    log.trace("Rate limiter '{}' refilled {} tokens ({}->{})",
                        name, tokensToAdd, current.tokens(), refilled.tokens());
                }
                return refilled;
            }
        }
    }

    /**
     * Gets a summary of the current state.
     */
    public State getState() {
        Level current = refill();
        // The bucket counts on a clock without a date: the time of day is this moment less the time since the refill
        return new State(name, current.tokens(), capacity, refillRate,
            Instant.now().minusNanos(nanoTime.getAsLong() - current.refilledAt()));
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
