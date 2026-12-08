package io.github.astroryan.commerce.shopify.client.graphql;

import io.github.astroryan.commerce.http.RetryPolicy;

import java.time.Duration;
import java.util.Map;

/**
 * What Shopify's GraphQL API adds to the retry rule of the core ({@link RetryPolicy#STANDARD}):
 * how a throttled request is recognised in a 200 response, and how long to wait before it is
 * sent again.
 */
final class GraphQLRetryPolicy {

    private GraphQLRetryPolicy() {
    }

    /** Shopify reports an empty cost bucket as an error with code THROTTLED in a 200 response. */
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
        return RetryPolicy.BASE_RETRY_DELAY;
    }
}
