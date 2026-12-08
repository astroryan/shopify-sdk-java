package io.github.astroryan.commerce.shopify.client.graphql;

import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import io.github.astroryan.commerce.shopify.exception.ShopifyHttpException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;

/**
 * When the GraphQL client sends a request again, and how long it waits before it does.
 *
 * Two kinds of failure are told apart:
 * <ul>
 *   <li>Shopify did not process the request: HTTP 429 and the GraphQL error {@code THROTTLED}.
 *       Every operation is sent again.</li>
 *   <li>It is unknown whether Shopify processed the request: HTTP 5xx. Only a replay-safe request
 *       is sent again (a query, or a mutation with an idempotency key), because a second
 *       {@code productCreate} would create a second product.</li>
 * </ul>
 * Connection failures and timeouts are not retried for any operation.
 */
final class GraphQLRetryPolicy {

    static final int MAX_RETRIES = 3;
    static final Duration BASE_RETRY_DELAY = Duration.ofSeconds(1);
    static final Duration MAX_RETRY_DELAY = Duration.ofSeconds(30);

    private GraphQLRetryPolicy() {
    }

    /**
     * @param replaySafe whether the request may be sent again after a failure that leaves open
     *                   whether Shopify processed it
     */
    static Retry retrySpec(boolean replaySafe) {
        return Retry.from(signals -> signals.flatMap(signal -> {
            Throwable failure = signal.failure();
            if (signal.totalRetries() >= MAX_RETRIES || !shouldRetry(failure, replaySafe)) {
                return Mono.<Long>error(failure);
            }
            return Mono.delay(retryDelay(failure, signal.totalRetries()));
        }));
    }

    static boolean shouldRetry(Throwable throwable, boolean replaySafe) {
        if (throwable instanceof ThrottledException) {
            return true;
        }
        if (throwable instanceof ShopifyHttpException) {
            ShopifyHttpException httpEx = (ShopifyHttpException) throwable;
            return httpEx.isRateLimited() || (replaySafe && httpEx.isServerError());
        }
        if (throwable instanceof WebClientResponseException) {
            WebClientResponseException webEx = (WebClientResponseException) throwable;
            int status = webEx.getStatusCode().value();
            return status == 429 || (replaySafe && status >= 500 && status < 600);
        }
        return false;
    }

    // Waits as long as Shopify asks (cost bucket refill or Retry-After), otherwise backs off exponentially
    static Duration retryDelay(Throwable failure, long retries) {
        Duration delay = null;
        if (failure instanceof ThrottledException) {
            delay = ((ThrottledException) failure).delay;
        } else if (failure instanceof ShopifyHttpException && ((ShopifyHttpException) failure).getHeaders() != null) {
            delay = retryAfter(((ShopifyHttpException) failure).getHeaders());
        }
        if (delay == null) {
            delay = BASE_RETRY_DELAY.multipliedBy(1L << Math.min(retries, 5));
        }
        return delay.compareTo(MAX_RETRY_DELAY) > 0 ? MAX_RETRY_DELAY : delay;
    }

    private static Duration retryAfter(Map<String, String> headers) {
        for (Map.Entry<String, String> header : headers.entrySet()) {
            if ("Retry-After".equalsIgnoreCase(header.getKey())) {
                try {
                    // Seconds, sent as a decimal such as "2.0"
                    return Duration.ofMillis((long) (Double.parseDouble(header.getValue().trim()) * 1000));
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return null;
    }

    static boolean isThrottled(GraphQLResponse response) {
        return response.getErrors().stream()
            .anyMatch(error -> error.getExtensions() != null && "THROTTLED".equals(error.getExtensions().get("code")));
    }

    // Time until the bucket holds the requested cost again, from extensions.cost
    static Duration throttleDelay(GraphQLResponse response) {
        if (response.getExtensions() != null && response.getExtensions().get("cost") instanceof Map<?, ?> cost
                && cost.get("requestedQueryCost") instanceof Number requested
                && cost.get("throttleStatus") instanceof Map<?, ?> status
                && status.get("currentlyAvailable") instanceof Number available
                && status.get("restoreRate") instanceof Number restoreRate
                && restoreRate.doubleValue() > 0) {
            double seconds = (requested.doubleValue() - available.doubleValue()) / restoreRate.doubleValue();
            if (seconds > 0) {
                return Duration.ofMillis((long) Math.ceil(seconds * 1000));
            }
        }
        return BASE_RETRY_DELAY;
    }

    /** Shopify reports an empty cost bucket as an error with code THROTTLED in a 200 response. */
    static final class ThrottledException extends RuntimeException {
        private final Duration delay;

        ThrottledException(Duration delay, ShopifyGraphQLException cause) {
            super(cause);
            this.delay = delay;
        }
    }
}
