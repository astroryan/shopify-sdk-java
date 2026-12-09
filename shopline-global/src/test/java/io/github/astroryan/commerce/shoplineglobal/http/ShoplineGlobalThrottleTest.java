package io.github.astroryan.commerce.shoplineglobal.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.http.HttpCall;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ShoplineGlobalThrottleTest {

    private static final HttpCall CALL = new HttpCall("GET", URI.create("https://acme.myshopline.com/x"), null, null);

    private static Duration timeToAcquire(ShoplineGlobalThrottle throttle, int calls) {
        long start = System.nanoTime();
        Flux.range(0, calls).concatMap(i -> throttle.acquire(CALL)).blockLast(Duration.ofSeconds(10));
        return Duration.ofNanos(System.nanoTime() - start);
    }

    @Test
    void aBurstOf40PassesAtOnceAndTheNextCallsPassAt4PerSecond() {
        ShoplineGlobalThrottle throttle = new ShoplineGlobalThrottle(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme"));
        assertThat(throttle.getCapacity()).isEqualTo(40);
        assertThat(throttle.getRefillRate()).isEqualTo(4);

        assertThat(timeToAcquire(throttle, 40)).as("the burst").isLessThan(Duration.ofMillis(200));
        // 8 more permits at 4 per second: about 2 seconds, less what was restored during the burst
        assertThat(timeToAcquire(throttle, 8)).as("after the burst").isBetween(Duration.ofMillis(1500), Duration.ofMillis(2600));
    }

    @Test
    void everyStoreHasItsOwnBucket() {
        ShoplineGlobalThrottle busy = new ShoplineGlobalThrottle(StoreRef.of(Platform.SHOPLINE_GLOBAL, "busy"));
        ShoplineGlobalThrottle quiet = new ShoplineGlobalThrottle(StoreRef.of(Platform.SHOPLINE_GLOBAL, "quiet"));
        timeToAcquire(busy, 40);

        assertThat(quiet.getAvailableTokens()).isEqualTo(40);
        assertThat(timeToAcquire(quiet, 1)).isLessThan(Duration.ofMillis(200));
    }
}
