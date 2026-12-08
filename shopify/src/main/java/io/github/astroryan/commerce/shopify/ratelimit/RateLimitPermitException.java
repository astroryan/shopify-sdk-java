package io.github.astroryan.commerce.shopify.ratelimit;

import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;

/**
 * Thrown when a rate limiter cannot give a permit: the requested cost is larger than the bucket
 * can ever hold, or the permit would not be available before the deadline of the request.
 */
public class RateLimitPermitException extends ShopifyApiException {

    public RateLimitPermitException(String message) {
        super(message);
    }
}
