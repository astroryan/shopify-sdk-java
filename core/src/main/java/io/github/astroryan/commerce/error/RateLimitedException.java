package io.github.astroryan.commerce.error;

import java.time.Duration;

/**
 * The platform throttled the call and the resends did not help, or the client-side throttle
 * cannot give a permit: the requested cost is larger than the bucket can ever hold, or the
 * permit would not be available before the deadline of the request.
 */
public class RateLimitedException extends CommerceException {

    private final Duration retryAfter;

    protected RateLimitedException(Builder builder, Duration retryAfter) {
        super(builder);
        this.retryAfter = retryAfter;
    }

    /** The wait the platform asked for, or null when it named none. */
    public Duration retryAfter() {
        return retryAfter;
    }
}
