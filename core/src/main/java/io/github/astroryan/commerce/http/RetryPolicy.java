package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import reactor.netty.channel.AbortedException;
import reactor.netty.http.client.PrematureCloseException;

import java.io.IOException;
import java.time.Duration;
import java.util.Optional;

/**
 * Decides whether a failed call is sent again, and after what wait. It is the only place of the
 * SDK that sends a request a second time: the transport follows no redirect and has no retry of
 * its own.
 *
 * The rule of {@link #STANDARD} is the same for all platforms:
 * <ul>
 *   <li>the platform did not process the request (it was throttled): every call is sent again,
 *       after the wait the platform asks for, otherwise after 1, 2 and 4 seconds;</li>
 *   <li>it is unknown whether the platform processed the request (HTTP 5xx, or the connection was
 *       dropped: reset or closed before the response, as a pooled connection is that the platform
 *       closed while it was idle): only a {@link ReplaySafety#SAFE} call is sent again, because a
 *       second {@code productCreate} would create a second product. A write whose connection was
 *       dropped fails with kind {@code TRANSPORT}, also when nothing of it had been written;</li>
 *   <li>a timeout, a connection that cannot be made, a redirect and everything else: never.</li>
 * </ul>
 * A call is sent again at most three times, and no wait is longer than 30 seconds: when the
 * platform asks for a longer one, the call is not sent again and the caller gets the
 * {@link RateLimitedException} with that wait. The resend after an HTTP 401 and a token refresh is
 * not part of this policy; {@link ApiCallExecutor} does it once.
 *
 * <b>What a caller does with a write that failed with kind {@code TRANSPORT} or {@code SERVER}.</b>
 * Neither says that the write did not arrive: a connection can close after the platform processed
 * the request and before its answer was read, and the policy cannot tell that case from a
 * connection that was closed before anything was sent. So the policy sends no write again, and the
 * caller must not do so blindly either: look the resource up by its ID or by a reference of the
 * caller's own first, and send the write again only when the platform does not have it.
 */
public interface RetryPolicy {

    int MAX_RETRIES = 3;
    Duration BASE_RETRY_DELAY = Duration.ofSeconds(1);
    Duration MAX_RETRY_DELAY = Duration.ofSeconds(30);

    RetryPolicy STANDARD = (failure, safety, retries) -> {
        // A response must exist: the client-side throttle also fails with RATE_LIMITED, without one
        boolean throttled = failure.kind() == ErrorKind.RATE_LIMITED && failure.httpStatus() > 0;
        boolean serverError = failure.kind() == ErrorKind.SERVER && failure.httpStatus() >= 500;
        boolean unknownOutcome = serverError || connectionDropped(failure);
        if (retries >= MAX_RETRIES || !(throttled || (unknownOutcome && safety == ReplaySafety.SAFE))) {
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
     * Whether the call failed without a response because its connection was reset or closed: what
     * Reactor Netty reports for a pooled connection that is no longer good. Not a timeout and not a
     * refused connection.
     */
    static boolean connectionDropped(CommerceException failure) {
        if (failure.kind() != ErrorKind.TRANSPORT || failure.httpStatus() != 0) {
            return false;
        }
        for (Throwable cause = failure.getCause(); cause != null; cause = cause.getCause()) {
            // The JDK words a reset "Connection reset", the native transports "Connection reset by peer"
            boolean reset = cause instanceof IOException && cause.getMessage() != null
                && cause.getMessage().contains("Connection reset");
            if (reset || cause instanceof PrematureCloseException || AbortedException.isConnectionReset(cause)) {
                return true;
            }
            if (cause.getCause() == cause) {
                break;
            }
        }
        return false;
    }

    /**
     * @param retries how often the call has been sent again already
     * @return the wait before the call is sent again, or empty when the failure goes to the caller
     */
    Optional<Duration> retryDelay(CommerceException failure, ReplaySafety safety, int retries);
}
