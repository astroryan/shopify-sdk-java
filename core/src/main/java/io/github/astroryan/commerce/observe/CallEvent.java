package io.github.astroryan.commerce.observe;

import io.github.astroryan.commerce.StoreRef;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * One HTTP exchange of a native call.
 *
 * @param operation       the name the caller of the pipeline gave the call
 * @param attempt         1 for the first send, 2 for the first resend
 * @param status          the HTTP status, or 0 when there was no response
 * @param responseHeaders the response headers, empty without a response. The platform's request
 *                        ID, throttle state and deprecation notice are read from here, because
 *                        their header names differ per platform
 */
public record CallEvent(StoreRef store, String operation, int attempt, int status, Duration duration,
                        Map<String, List<String>> responseHeaders) {
}
