package io.github.astroryan.commerce.cafe24.http;

import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The throttle reacts to each header Cafe24 documents: the bucket header, the two usage and the two remain headers, and Retry-After. */
class Cafe24ThrottleTest {

    private static final HttpCall CALL = new HttpCall("GET", URI.create("https://acmemall.cafe24api.com/api/v2/admin/orders"), Map.of(), null);

    private final Cafe24Throttle throttle = new Cafe24Throttle("acmemall", Clock.fixed(Instant.parse("2026-12-09T10:00:00Z"), ZoneOffset.UTC));

    private static HttpResult response(int status, String... headers) {
        Map<String, List<String>> map = new LinkedHashMap<>();
        for (int i = 0; i < headers.length; i += 2) {
            map.put(headers[i], List.of(headers[i + 1]));
        }
        return new HttpResult(status, map, null);
    }

    @Test
    void aNewMallHasTheDocumentedBucketAndNoPause() {
        assertThat(throttle.available()).isEqualTo(40);
        assertThat(throttle.pause()).isZero();
        throttle.acquire(CALL).block(Duration.ofSeconds(1));
        assertThat(throttle.available()).isEqualTo(39);
    }

    @Test
    void theBucketIsCorrectedFromTheCallLimitHeader() {
        throttle.update(response(200, "X-Api-Call-Limit", "32/40"));
        assertThat(throttle.available()).isEqualTo(8);

        // Header names arrive in any case; a value that is not used/limit changes nothing
        throttle.update(response(200, "x-api-call-limit", "39/40"));
        assertThat(throttle.available()).isEqualTo(1);
        throttle.update(response(200, "X-Api-Call-Limit", "many"));
        assertThat(throttle.available()).isEqualTo(1);
    }

    @Test
    void aUsedUpCallQuotaPausesTheMallForTheRemainingSeconds() {
        throttle.update(response(200, "X-Cafe24-Call-Usage", "100", "X-Cafe24-Call-Remain", "42"));

        assertThat(throttle.pause()).isEqualTo(Duration.ofSeconds(42));
    }

    @Test
    void aUsedUpTimeQuotaPausesTheMallForTheRemainingSeconds() {
        throttle.update(response(200, "X-Cafe24-Time-Usage", "120%", "X-Cafe24-Time-Remain", "17"));

        assertThat(throttle.pause()).isEqualTo(Duration.ofSeconds(17));
    }

    @Test
    void aUsageBelowOneHundredPercentDoesNotPause() {
        throttle.update(response(200, "X-Cafe24-Call-Usage", "80", "X-Cafe24-Call-Remain", "42",
            "X-Cafe24-Time-Usage", "99.5", "X-Cafe24-Time-Remain", "17"));

        assertThat(throttle.pause()).isZero();
    }

    @Test
    void aRemainHeaderAlonePausesBecauseItIsOnlySentForAUsedUpQuota() {
        throttle.update(response(200, "X-Cafe24-Call-Remain", "5"));
        assertThat(throttle.pause()).isEqualTo(Duration.ofSeconds(5));

        // The longer of two pauses stays
        throttle.update(response(200, "X-Cafe24-Time-Remain", "3"));
        assertThat(throttle.pause()).isEqualTo(Duration.ofSeconds(5));
    }

    @Test
    void a429PausesTheMallForItsRetryAfter() {
        throttle.update(response(429, "X-Api-Call-Limit", "40/40", "Retry-After", "30"));

        assertThat(throttle.available()).isZero();
        assertThat(throttle.pause()).isEqualTo(Duration.ofSeconds(30));
    }

    @Test
    void aCallWaitsForAShortPauseAndFailsAtOnceForALongOne() {
        Cafe24Throttle live = new Cafe24Throttle("acmemall");
        live.update(response(200, "X-Cafe24-Call-Usage", "100", "X-Cafe24-Call-Remain", "0.4"));
        long start = System.nanoTime();
        live.acquire(CALL).block(Duration.ofSeconds(5));
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isGreaterThanOrEqualTo(Duration.ofMillis(300));

        // The documentation's example of Retry-After is an hour: the call is not held, the caller learns the wait
        throttle.update(response(429, "Retry-After", "3600"));
        assertThatThrownBy(() -> throttle.acquire(CALL).block(Duration.ofSeconds(1)))
            .isInstanceOfSatisfying(RateLimitedException.class,
                failure -> assertThat(failure.retryAfter()).isEqualTo(Duration.ofHours(1)));
    }
}
