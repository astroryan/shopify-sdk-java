package io.github.astroryan.commerce.cafe24.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.ErrorDecoder;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.http.LeakyBucketThrottle;
import io.github.astroryan.commerce.http.Throttle;
import reactor.core.publisher.Mono;

import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The client-side limit of one mall, for Cafe24's two layers.
 *
 * <ul>
 *   <li>Burst: a leaky bucket of 40 calls that drains 2 per second. Every response reports it in
 *       {@code X-Api-Call-Limit: used/limit}, and the bucket is corrected from that.</li>
 *   <li>Quota: 3,000 calls and 600 seconds of processing time per 10 minutes. Cafe24 reports the
 *       usage in percent ({@code X-Cafe24-Call-Usage}, {@code X-Cafe24-Time-Usage}) and, once a
 *       quota is used up, the seconds until it is free again ({@code X-Cafe24-Call-Remain},
 *       {@code X-Cafe24-Time-Remain}). All calls of the mall then pause for that time: a call sent
 *       while blocked lengthens the block.</li>
 * </ul>
 * A 429 pauses the mall for its {@code Retry-After}. A call whose pause would be longer than
 * {@link LeakyBucketThrottle#DEFAULT_MAX_WAIT} fails at once with {@code RateLimitedException},
 * which names the wait.
 *
 * <p>Not confirmed with a real mall: whether Cafe24 counts per mall, per mall and app, or per
 * token (two official pages disagree; one instance per mall and app is the stricter reading), the
 * exact text of the header values, and whether {@code Retry-After} is always sent.
 */
public final class Cafe24Throttle implements Throttle {

    static final int BUCKET_CAPACITY = 40;
    static final int DRAIN_PER_SECOND = 2;
    static final String BUCKET_HEADER = "X-Api-Call-Limit";
    static final String[] QUOTAS = {"X-Cafe24-Call", "X-Cafe24-Time"};

    private final LeakyBucketThrottle bucket;
    private final Clock clock;
    private final AtomicLong pausedUntilMillis = new AtomicLong();

    public Cafe24Throttle(String mallId) {
        this(mallId, Clock.systemUTC());
    }

    Cafe24Throttle(String mallId, Clock clock) {
        this.bucket = new LeakyBucketThrottle("cafe24:" + mallId, BUCKET_CAPACITY, DRAIN_PER_SECOND);
        this.clock = clock;
    }

    @Override
    public Mono<Void> acquire(HttpCall call) {
        return Mono.defer(() -> {
            Duration pause = pause();
            if (pause.isZero()) {
                return bucket.acquire(call);
            }
            if (pause.compareTo(LeakyBucketThrottle.DEFAULT_MAX_WAIT) > 0) {
                return Mono.error(CommerceException
                    .builder(ErrorKind.RATE_LIMITED, "Cafe24 blocks the calls of this mall for another "
                        + pause.toSeconds() + " s")
                    .retryAfter(pause).build());
            }
            return Mono.delay(pause).then(bucket.acquire(call));
        });
    }

    @Override
    public void update(HttpResult result) {
        int[] bucketState = usedAndLimit(result.header(BUCKET_HEADER));
        if (bucketState != null) {
            bucket.updateFromHeaders(bucketState[1] - bucketState[0], bucketState[1]);
        }
        for (String quota : QUOTAS) {
            Double usage = number(result.header(quota + "-Usage"));
            Double remain = number(result.header(quota + "-Remain"));
            // Remain is sent only for a quota that is used up; a usage below 100 % says it is not
            if (remain != null && remain > 0 && (usage == null || usage >= 100)) {
                pauseFor(Duration.ofMillis((long) (remain * 1000)));
            }
        }
        if (result.status() == 429) {
            Duration retryAfter = ErrorDecoder.retryAfter(result);
            if (retryAfter != null) {
                pauseFor(retryAfter);
            }
        }
    }

    /** How long the calls of the mall are still paused; zero when they are not. */
    Duration pause() {
        return Duration.ofMillis(Math.max(0, pausedUntilMillis.get() - clock.millis()));
    }

    /** The calls the bucket has left, by the client's own count. */
    int available() {
        return bucket.getAvailableTokens();
    }

    private void pauseFor(Duration time) {
        pausedUntilMillis.accumulateAndGet(clock.millis() + time.toMillis(), Math::max);
    }

    /** {@code "8/40"} as {8, 40}; null for anything else. */
    private static int[] usedAndLimit(String header) {
        if (header == null) {
            return null;
        }
        String[] parts = header.trim().split("/");
        try {
            return parts.length == 2 ? new int[] {Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim())} : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** {@code "85"}, {@code "85.5"} or {@code "85%"}; null for anything else. */
    private static Double number(String header) {
        if (header == null) {
            return null;
        }
        try {
            return Double.parseDouble(header.trim().replace("%", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
