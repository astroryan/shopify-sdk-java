package io.github.astroryan.commerce.spi;

import io.github.astroryan.commerce.StoreRef;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * What an adapter has read about a store and may reuse for a short time: its currency, its default
 * language. A value is trusted for {@code maxAge} from the moment it was read and read again with
 * the first use after that. Callers that ask while a read is under way share it; a read that fails
 * or finds nothing is not kept.
 *
 * <p>The store's currency is kept for {@link #STORE_CURRENCY_MAX_AGE} on all four platforms, so a
 * write with a price is checked against a currency that is at most that old.
 *
 * <p><b>The race that remains.</b> Every platform takes a price as a bare amount, in whatever the
 * store's currency is when the write is processed. A merchant who changes the store's currency
 * within {@code maxAge} of the last read, or between a fresh read and the write that follows it, is
 * not noticed: the amount of the old currency is then written as an amount of the new one. No
 * platform offers a write that is conditional on the currency, so the SDK cannot close this; it
 * only bounds how old the currency it checked against can be.
 *
 * @param <T> the value kept per store
 */
public final class StoreFactCache<T> {

    /** How long the currency an adapter read from a store is trusted (the owner's decision of 2026-12-09). */
    public static final Duration STORE_CURRENCY_MAX_AGE = Duration.ofMinutes(5);

    private static final Duration FOR_GOOD = Duration.ofMillis(Long.MAX_VALUE);

    private final Clock clock;
    private final Duration maxAge;
    private final Map<StoreRef, Entry<T>> entries = new ConcurrentHashMap<>();

    public StoreFactCache(Clock clock, Duration maxAge) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.maxAge = Objects.requireNonNull(maxAge, "maxAge");
    }

    /**
     * The value of the store: the one read less than {@code maxAge} ago, otherwise the result of
     * {@code read}, which is then kept.
     */
    public Mono<T> get(StoreRef store, Supplier<Mono<T>> read) {
        return Mono.defer(() -> entries.compute(store, (key, entry) ->
            entry != null && !entry.expired(clock.instant(), maxAge) ? entry : new Entry<>(read, clock)).value);
    }

    private static final class Entry<T> {

        // Null until the read has brought a value
        private volatile Instant readAt;
        // The read ended without a value: the next use starts a new one
        private volatile boolean spent;
        private final Mono<T> value;

        Entry(Supplier<Mono<T>> read, Clock clock) {
            this.value = Mono.defer(read)
                .doOnSuccess(found -> {
                    if (found == null) {
                        spent = true;
                    } else {
                        readAt = clock.instant();
                    }
                })
                .doOnError(failure -> spent = true)
                .cache(found -> FOR_GOOD, failure -> Duration.ZERO, () -> Duration.ZERO);
        }

        boolean expired(Instant now, Duration maxAge) {
            Instant read = readAt;
            return spent || (read != null && !now.isBefore(read.plus(maxAge)));
        }
    }
}
