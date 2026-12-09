package io.github.astroryan.commerce.shoplineasia.http;

import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.http.HttpCall;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.Disposable;
import reactor.core.publisher.Flux;
import reactor.test.StepVerifier;

import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import static org.assertj.core.api.Assertions.assertThat;

/** 20 requests in any one second, counted by the client. The clock of the throttle is set by hand. */
class ShoplineAsiaThrottleTest {

    private static final HttpCall CALL = new HttpCall("GET", URI.create("https://open.shopline.io/v1/orders"), Map.of(), null);

    private final AtomicLong nanos = new AtomicLong(5_000_000_000L);
    private final ShoplineAsiaThrottle throttle = new ShoplineAsiaThrottle(nanos::get);

    // In virtual time a call that had to wait would never complete, however fast or slow the machine is
    private void passAtOnce(int calls) {
        StepVerifier.withVirtualTime(() -> Flux.range(0, calls).concatMap(i -> throttle.acquire(CALL)))
            .expectSubscription()
            .expectComplete()
            .verify(Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("Should let 20 calls through at once and hold the 21st until the first is one second old")
    void holdsTheTwentyFirstCall() {
        passAtOnce(20);
        nanos.addAndGet(Duration.ofMillis(400).toNanos());

        StepVerifier.withVirtualTime(() -> throttle.acquire(CALL))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(599))
            .thenAwait(Duration.ofMillis(1))
            .expectComplete()
            .verify(Duration.ofSeconds(5));
    }

    @Test
    @DisplayName("Should let the next 20 calls through at once when the second has passed")
    void opensAgainAfterTheWindow() {
        passAtOnce(20);
        nanos.addAndGet(Duration.ofSeconds(1).toNanos());

        passAtOnce(20);
    }

    @Test
    @DisplayName("Should give waiting calls later seconds in turn: the 41st of a burst waits two seconds")
    void queuesBurstsSecondBySecond() {
        passAtOnce(20);
        List<Disposable> waiting = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            waiting.add(throttle.acquire(CALL).subscribe());
        }

        StepVerifier.withVirtualTime(() -> throttle.acquire(CALL))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(1999))
            .thenAwait(Duration.ofMillis(1))
            .expectComplete()
            .verify(Duration.ofSeconds(5));
        waiting.forEach(Disposable::dispose);
    }

    @Test
    @DisplayName("Should fail with RATE_LIMITED and no HTTP status when the turn is more than a minute away")
    void failsWhenTheWaitIsTooLong() {
        List<Disposable> waiting = new ArrayList<>();
        // 20 at once and 60 more seconds of 20 each: the last of them waits exactly one minute
        for (int i = 0; i < 20 * 61; i++) {
            waiting.add(throttle.acquire(CALL).subscribe());
        }

        StepVerifier.create(throttle.acquire(CALL))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(RateLimitedException.class);
                assertThat(((RateLimitedException) error).kind()).isEqualTo(ErrorKind.RATE_LIMITED);
                // Without a status the retry policy does not send the call again
                assertThat(((RateLimitedException) error).httpStatus()).isZero();
            })
            .verify(Duration.ofSeconds(5));
        waiting.forEach(Disposable::dispose);
    }
}
