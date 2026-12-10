package io.github.astroryan.commerce.observe;

import io.github.astroryan.commerce.StoreRef;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * One HTTP exchange of a native call.
 *
 * @param operation       the name the caller of the pipeline gave the call
 * @param attempt         1 for the first send, 2 for the first resend
 * @param status          the HTTP status, or 0 when there was no response
 * @param responseHeaders the response headers a listener may see, empty without a response: only
 *                        those of {@link #DIAGNOSTIC_HEADERS} and the ones the platform's executor
 *                        adds, never all of them (a response can carry {@code Set-Cookie} or a
 *                        token). The platform's request ID, throttle state and deprecation notice
 *                        are read from here, because their header names differ per platform
 */
public record CallEvent(StoreRef store, String operation, int attempt, int status, Duration duration,
                        Map<String, List<String>> responseHeaders) {

    /**
     * The response headers every executor passes on to listeners, in lower case: request and trace
     * IDs, throttle state, API version and deprecation notices of the four platforms. None of them
     * holds a credential.
     */
    public static final Set<String> DIAGNOSTIC_HEADERS = Set.of(
        "date", "content-type", "retry-after", "deprecation", "sunset", "warning",
        "x-request-id", "x-trace-id", "traceid",
        "ratelimit-limit", "ratelimit-remaining", "ratelimit-reset",
        "x-ratelimit-limit", "x-ratelimit-remaining", "x-ratelimit-reset",
        "x-shopify-shop-api-call-limit", "x-shopify-api-version", "x-shopify-api-deprecated-reason",
        "x-api-call-limit", "x-cafe24-api-version",
        "x-cafe24-call-usage", "x-cafe24-call-remain", "x-cafe24-time-usage", "x-cafe24-time-remain");
}
