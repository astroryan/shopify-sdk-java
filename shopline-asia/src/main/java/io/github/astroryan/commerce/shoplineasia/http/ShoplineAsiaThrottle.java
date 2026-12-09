package io.github.astroryan.commerce.shoplineasia.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.Throttle;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.function.LongSupplier;

/**
 * The client-side limit of one SHOPLINE Asia store: at most {@value #REQUESTS_PER_WINDOW} requests
 * in any one second. The platform sends no rate-limit header, so the client counts by itself; a
 * call beyond the limit waits for the moment the oldest of the last 20 sends is one second old.
 *
 * A token bucket is not used here: the platform describes a fixed window ("blocked until the next
 * time window starts"), and a bucket of 20 refilled at 20 per second lets 40 requests into one
 * window after an idle moment.
 *
 * Not confirmed with a live store: what the 20 is counted per (token, merchant or IP), and the
 * unpublished limit of app tokens. Both are the two constants below.
 *
 * Source: https://open-api.docs.shoplineapp.com/docs/openapi-request-example (read 2026-12-09).
 */
public final class ShoplineAsiaThrottle implements Throttle {

    static final int REQUESTS_PER_WINDOW = 20;
    static final Duration WINDOW = Duration.ofSeconds(1);
    /** The longest a call waits for its turn before it fails with {@code RATE_LIMITED}. */
    static final Duration MAX_WAIT = Duration.ofMinutes(1);

    private final LongSupplier nanoTime;
    /** The send times of the last requests, oldest first; at most {@link #REQUESTS_PER_WINDOW}. */
    private final ArrayDeque<Long> sends = new ArrayDeque<>();

    public ShoplineAsiaThrottle() {
        this(System::nanoTime);
    }

    /** @param nanoTime the clock the window is counted on; {@code System::nanoTime} outside tests */
    public ShoplineAsiaThrottle(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    @Override
    public Mono<Void> acquire(HttpCall call) {
        return Mono.defer(() -> {
            long wait = reserve();
            if (wait < 0) {
                return Mono.error(CommerceException.builder(ErrorKind.RATE_LIMITED,
                    "More SHOPLINE Asia calls are waiting than " + REQUESTS_PER_WINDOW + " per second can send within "
                        + MAX_WAIT.toSeconds() + " s").build());
            }
            return wait == 0 ? Mono.empty() : Mono.delay(Duration.ofNanos(wait)).then();
        });
    }

    /** Books the next free send time. @return the wait in nanoseconds, or -1 when it is longer than the maximum */
    private synchronized long reserve() {
        long now = nanoTime.getAsLong();
        long slot = now;
        if (sends.size() == REQUESTS_PER_WINDOW) {
            slot = Math.max(now, sends.peekFirst() + WINDOW.toNanos());
            if (slot - now > MAX_WAIT.toNanos()) {
                return -1;
            }
            sends.pollFirst();
        }
        sends.addLast(slot);
        return slot - now;
    }
}
