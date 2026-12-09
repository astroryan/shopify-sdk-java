package io.github.astroryan.commerce.shopify.http;

import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.http.LeakyBucketThrottle;

/**
 * The request bucket of the REST Admin API for one store: 40 requests, 2 restored per second,
 * corrected from the header {@code X-Shopify-Shop-Api-Call-Limit: 32/40} of each response. A Plus
 * store has a larger bucket; the header's maximum is not applied to the bucket size, so such a
 * store is throttled more than it needs to be.
 */
public final class ShopifyRestThrottle extends LeakyBucketThrottle {

    static final String CALL_LIMIT = "X-Shopify-Shop-Api-Call-Limit";
    static final int BUCKET_SIZE = 40;
    static final int RESTORED_PER_SECOND = 2;

    public ShopifyRestThrottle() {
        super("shopify-rest", BUCKET_SIZE, RESTORED_PER_SECOND);
    }

    @Override
    public void update(HttpResult result) {
        String limit = result.header(CALL_LIMIT);
        if (limit == null) {
            return;
        }
        String[] parts = limit.split("/");
        try {
            int used = Integer.parseInt(parts[0].trim());
            int maximum = Integer.parseInt(parts[1].trim());
            updateFromHeaders(maximum - used, maximum);
        } catch (NumberFormatException | ArrayIndexOutOfBoundsException e) {
            // an unreadable header changes nothing
        }
    }
}
