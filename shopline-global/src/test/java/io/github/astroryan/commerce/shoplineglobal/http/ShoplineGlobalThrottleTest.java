package io.github.astroryan.commerce.shoplineglobal.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.http.HttpCall;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.test.scheduler.VirtualTimeScheduler;

import java.net.URI;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The bucket counts on the clock of a virtual-time scheduler, which also runs its waits: a call that passes
 * "at once" completes without the time being moved, and a wait is as long as the test moves the time. No
 * test measures the time of the machine.
 */
class ShoplineGlobalThrottleTest {

    private static final HttpCall CALL = new HttpCall("GET", URI.create("https://acme.myshopline.com/x"), null, null);
    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final VirtualTimeScheduler time = VirtualTimeScheduler.create();

    private ShoplineGlobalThrottle throttle(String handle) {
        return new ShoplineGlobalThrottle(StoreRef.of(Platform.SHOPLINE_GLOBAL, handle), () -> time.now(TimeUnit.NANOSECONDS));
    }

    /** Emits {@code name} when all the calls have their permit. */
    private static Mono<String> acquire(ShoplineGlobalThrottle throttle, int calls, String name) {
        return Flux.range(0, calls).concatMap(i -> throttle.acquire(CALL)).then(Mono.just(name));
    }

    @Test
    void aBurstOf40PassesAtOnceAndTheNextCallsPassAt4PerSecond() {
        ShoplineGlobalThrottle throttle = throttle("acme");
        assertThat(throttle.getCapacity()).isEqualTo(40);
        assertThat(throttle.getRefillRate()).isEqualTo(4);

        StepVerifier.withVirtualTime(() -> acquire(throttle, 40, "the burst").concatWith(acquire(throttle, 8, "after the burst")),
                () -> time, Long.MAX_VALUE)
            .expectSubscription()
            // without any time passing
            .expectNext("the burst")
            // 8 more permits at 4 per second: 2 seconds
            .expectNoEvent(Duration.ofMillis(1999))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("after the burst")
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    void everyStoreHasItsOwnBucket() {
        ShoplineGlobalThrottle busy = throttle("busy");
        ShoplineGlobalThrottle quiet = throttle("quiet");

        StepVerifier.withVirtualTime(() -> Flux.concat(acquire(busy, 40, "busy"),
                    Mono.fromSupplier(() -> "quiet has " + quiet.getAvailableTokens()), acquire(quiet, 1, "quiet")),
                () -> time, Long.MAX_VALUE)
            .expectSubscription()
            // the store that used its burst does not make the other one wait: no time passes
            .expectNext("busy", "quiet has 40", "quiet")
            .expectComplete()
            .verify(TIMEOUT);
        assertThat(busy.getAvailableTokens()).isZero();
    }
}
