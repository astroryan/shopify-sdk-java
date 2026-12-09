package io.github.astroryan.commerce.shopify.http;

import com.fasterxml.jackson.core.JsonFactory;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.http.LeakyBucketThrottle;
import io.github.astroryan.commerce.http.Throttle;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.time.Duration;
import java.util.function.LongSupplier;

/**
 * The cost bucket of the Admin GraphQL API for one store. Its size and restore rate depend on the
 * store's plan, so they are taken from {@code extensions.cost.throttleStatus} of each response;
 * before the first response nothing is known and nothing waits.
 *
 * The pipeline's {@link #acquire(HttpCall)} cannot see what a query costs, so the Admin client
 * reserves the estimated cost with {@link #reserve(int)} before it hands the call to the pipeline.
 */
public final class ShopifyCostThrottle implements Throttle {

    private static final JsonFactory JSON = new ObjectMapper().getFactory();

    private final LongSupplier nanoTime;
    private double available;
    private double maximum;
    private double restoreRate;
    private long updatedNanos;

    public ShopifyCostThrottle() {
        this(System::nanoTime);
    }

    /** @param nanoTime the clock the bucket is restored by; a test passes the clock of its virtual time */
    ShopifyCostThrottle(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    /** Waits until the bucket holds {@code cost} points and takes them. */
    public Mono<Void> reserve(int cost) {
        return Mono.defer(() -> {
            Duration wait = take(cost);
            if (wait.isZero()) {
                return Mono.empty();
            }
            if (wait.compareTo(LeakyBucketThrottle.DEFAULT_MAX_WAIT) > 0) {
                return Mono.error(CommerceException.builder(ErrorKind.RATE_LIMITED,
                    "The cost bucket cannot hold " + cost + " points within " + LeakyBucketThrottle.DEFAULT_MAX_WAIT.toSeconds() + " s").build());
            }
            return Mono.delay(wait).then(reserve(cost));
        });
    }

    /** Nothing to do here: the cost was reserved before the call entered the pipeline. */
    @Override
    public Mono<Void> acquire(HttpCall call) {
        return Mono.empty();
    }

    @Override
    public void update(HttpResult result) {
        JsonNode status = throttleStatus(result.body());
        if (status != null && status.path("restoreRate").asDouble(0) > 0) {
            synchronized (this) {
                maximum = status.path("maximumAvailable").asDouble();
                available = status.path("currentlyAvailable").asDouble();
                restoreRate = status.path("restoreRate").asDouble();
                updatedNanos = nanoTime.getAsLong();
            }
        }
    }

    // Returns no wait after taking the points, or the wait until they are there
    private synchronized Duration take(int cost) {
        if (restoreRate <= 0) {
            return Duration.ZERO;
        }
        long now = nanoTime.getAsLong();
        available = Math.min(maximum, available + (now - updatedNanos) / 1e9 * restoreRate);
        updatedNanos = now;
        // A query above the bucket size can never be covered; Shopify decides about it
        if (available >= cost || cost > maximum) {
            available -= Math.min(cost, available);
            return Duration.ZERO;
        }
        return Duration.ofMillis((long) Math.ceil((cost - available) / restoreRate * 1000));
    }

    // Reads extensions.cost.throttleStatus without building the tree of the whole response
    private static JsonNode throttleStatus(byte[] body) {
        try (JsonParser parser = JSON.createParser(body)) {
            if (parser.nextToken() != JsonToken.START_OBJECT) {
                return null;
            }
            while (parser.nextToken() == JsonToken.FIELD_NAME) {
                String name = parser.currentName();
                parser.nextToken();
                if (name.equals("extensions")) {
                    JsonNode extensions = parser.readValueAsTree();
                    return extensions.path("cost").path("throttleStatus");
                }
                parser.skipChildren();
            }
            return null;
        } catch (IOException e) {
            return null;
        }
    }
}
