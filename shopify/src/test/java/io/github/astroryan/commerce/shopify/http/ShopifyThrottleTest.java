package io.github.astroryan.commerce.shopify.http;

import io.github.astroryan.commerce.http.HttpResult;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** The two client-side throttles. Elapsed time is asserted as a lower bound only. */
class ShopifyThrottleTest {

    @Test
    void theCostBucketIsUnknownUntilAResponseDescribesIt() {
        ShopifyCostThrottle throttle = new ShopifyCostThrottle();

        assertThat(elapsed(() -> throttle.reserve(900).block())).isLessThan(Duration.ofMillis(200));
    }

    @Test
    void aReservationWaitsUntilTheBucketOfTheLastResponseHoldsTheCost() {
        ShopifyCostThrottle throttle = new ShopifyCostThrottle();
        throttle.update(response(50));

        // 50 points are there, 100 are restored per second: 30 need no wait, then 70 more need half a second
        assertThat(elapsed(() -> throttle.reserve(30).block())).isLessThan(Duration.ofMillis(200));
        assertThat(elapsed(() -> throttle.reserve(70).block())).isGreaterThanOrEqualTo(Duration.ofMillis(400));
    }

    @Test
    void aResponseWithoutCostDataChangesNothing() {
        ShopifyCostThrottle throttle = new ShopifyCostThrottle();
        throttle.update(response(0));
        throttle.update(new HttpResult(200, Map.of(), "{\"data\": {\"shop\": {\"name\": \"x\"}}}".getBytes(StandardCharsets.UTF_8)));
        throttle.update(new HttpResult(502, Map.of(), "<html>".getBytes(StandardCharsets.UTF_8)));

        assertThat(elapsed(() -> throttle.reserve(40).block())).isGreaterThanOrEqualTo(Duration.ofMillis(300));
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

    private static Duration elapsed(Runnable action) {
        long start = System.nanoTime();
        action.run();
        return Duration.ofNanos(System.nanoTime() - start);
    }
}
