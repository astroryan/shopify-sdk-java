package io.github.astroryan.commerce.shopify.http;

import io.github.astroryan.commerce.http.HttpResult;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.test.scheduler.VirtualTimeScheduler;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The two client-side throttles. The cost bucket counts on the clock of a virtual-time scheduler, which
 * also runs its waits: a reservation that needs no wait completes without the time being moved, and a
 * wait is exactly as long as the test moves the time. No test measures the time of the machine.
 */
class ShopifyThrottleTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);

    private final VirtualTimeScheduler time = VirtualTimeScheduler.create();
    private final ShopifyCostThrottle cost = new ShopifyCostThrottle(() -> time.now(TimeUnit.NANOSECONDS));

    @Test
    void theCostBucketIsUnknownUntilAResponseDescribesIt() {
        StepVerifier.withVirtualTime(() -> cost.reserve(900), () -> time, Long.MAX_VALUE)
            .expectSubscription()
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    void aReservationWaitsUntilTheBucketOfTheLastResponseHoldsTheCost() {
        cost.update(response(50));

        // 50 points are there, 100 are restored per second: 30 need no wait, then 70 more need half a second
        StepVerifier.withVirtualTime(() -> cost.reserve(30).then(Mono.just("30 reserved")).concatWith(cost.reserve(70).then(Mono.just("70 reserved"))),
                () -> time, Long.MAX_VALUE)
            .expectSubscription()
            .expectNext("30 reserved")
            .expectNoEvent(Duration.ofMillis(499))
            .thenAwait(Duration.ofMillis(1))
            .expectNext("70 reserved")
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    void aResponseWithoutCostDataChangesNothing() {
        cost.update(response(0));
        cost.update(new HttpResult(200, Map.of(), "{\"data\": {\"shop\": {\"name\": \"x\"}}}".getBytes(StandardCharsets.UTF_8)));
        cost.update(new HttpResult(502, Map.of(), "<html>".getBytes(StandardCharsets.UTF_8)));

        // still the empty bucket of the first response: 40 points at 100 per second
        StepVerifier.withVirtualTime(() -> cost.reserve(40), () -> time, Long.MAX_VALUE)
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(399))
            .thenAwait(Duration.ofMillis(1))
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    void theRestBucketFollowsTheCallLimitHeader() {
        ShopifyRestThrottle throttle = new ShopifyRestThrottle();
        assertThat(throttle.getAvailableTokens()).isEqualTo(40);

        throttle.update(new HttpResult(200, Map.of("x-shopify-shop-api-call-limit", List.of("32/40")), null));
        assertThat(throttle.getAvailableTokens()).isBetween(8, 9);

        throttle.update(new HttpResult(200, Map.of("X-Shopify-Shop-Api-Call-Limit", List.of("garbage")), null));
        throttle.update(new HttpResult(200, Map.of(), null));
        assertThat(throttle.getAvailableTokens()).isBetween(8, 9);
    }

    private static HttpResult response(int currentlyAvailable) {
        String body = "{\"data\": {\"products\": {\"nodes\": [{\"id\": \"1\"}]}}, \"extensions\": {\"cost\": {\"requestedQueryCost\": 12, "
            + "\"throttleStatus\": {\"maximumAvailable\": 2000.0, \"currentlyAvailable\": " + currentlyAvailable + ", \"restoreRate\": 100.0}}}}";
        return new HttpResult(200, Map.of(), body.getBytes(StandardCharsets.UTF_8));
    }
}
