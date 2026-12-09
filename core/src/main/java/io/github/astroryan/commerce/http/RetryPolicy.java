package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;

import java.time.Duration;
import java.util.Optional;

/**
 * Decides whether a failed call is sent again, and after what wait.
 *
 * The rule of {@link #STANDARD} is the same for all platforms:
 * <ul>
 *   <li>the platform did not process the request (it was throttled): every call is sent again,
 *       after the wait the platform asks for, otherwise after 1, 2 and 4 seconds;</li>
 *   <li>it is unknown whether the platform processed the request (HTTP 5xx): only a
 *       {@link ReplaySafety#SAFE} call is sent again, because a second {@code productCreate}
 *       would create a second product;</li>
 *   <li>a connection failure, a timeout and everything else: never.</li>
 * </ul>
 * A call is sent again at most three times, and no wait is longer than 30 seconds: when the
 * platform asks for a longer one, the call is not sent again and the caller gets the
 * {@link RateLimitedException} with that wait. The resend after an HTTP 401 and a token refresh is
 * not part of this policy; {@link ApiCallExecutor} does it once.
 */
public interface RetryPolicy {

    int MAX_RETRIES = 3;
    Duration BASE_RETRY_DELAY = Duration.ofSeconds(1);
    Duration MAX_RETRY_DELAY = Duration.ofSeconds(30);

    RetryPolicy STANDARD = (failure, safety, retries) -> {
        // A response must exist: the client-side throttle also fails with RATE_LIMITED, without one
        boolean throttled = failure.kind() == ErrorKind.RATE_LIMITED && failure.httpStatus() > 0;
        boolean serverError = failure.kind() == ErrorKind.SERVER && failure.httpStatus() >= 500;
        if (retries >= MAX_RETRIES || !(throttled || (serverError && safety == ReplaySafety.SAFE))) {
            return Optional.empty();
        }
        Duration delay = failure instanceof RateLimitedException limited ? limited.retryAfter() : null;
        if (delay == null) {
            return Optional.of(BASE_RETRY_DELAY.multipliedBy(1L << retries));
        }
        // A wait the platform asks for is never cut short: a resend before it is over reaches a
        // platform that still blocks, and on some (Cafe24) lengthens the block
        return delay.compareTo(MAX_RETRY_DELAY) > 0 ? Optional.empty() : Optional.of(delay);
    };

    /**
     * @param retries how often the call has been sent again already
     * @return the wait before the call is sent again, or empty when the failure goes to the caller
     */
    Optional<Duration> retryDelay(CommerceException failure, ReplaySafety safety, int retries);
}
