package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;

import java.time.Duration;

/** Turns a platform's failed response into an exception. One implementation per platform API. */
public interface ErrorDecoder {

    /** Decides by the HTTP status alone. */
    ErrorDecoder BY_STATUS = (store, result) -> result.status() >= 400 ? fromStatus(store, result).build() : null;

    /**
     * Called for every response, because a platform can report a failure with status 200.
     *
     * @return the failure, or null when the response is a success. A throttled response is
     *         returned with kind {@code RATE_LIMITED} and the wait the platform asks for.
     */
    CommerceException decode(StoreRef store, HttpResult result);

    /**
     * What the status and the standard headers of a failed response say: the kind, the status,
     * the body, and the {@code Retry-After} wait. A platform decoder starts here and adds what
     * the platform's error body holds; {@code message(..)} replaces the message {@code HTTP <status>}.
     */
    static CommerceException.Builder fromStatus(StoreRef store, HttpResult result) {
        return CommerceException.builder(ErrorKind.ofHttpStatus(result.status()), "HTTP " + result.status())
            .store(store)
            .httpStatus(result.status())
            .rawBody(result.bodyText())
            .retryAfter(retryAfter(result));
    }

    /** The {@code Retry-After} header as a wait, or null without a usable one. */
    static Duration retryAfter(HttpResult result) {
        String value = result.header("Retry-After");
        if (value == null) {
            return null;
        }
        try {
            // Seconds, also sent as a decimal such as "2.0"
            return Duration.ofMillis((long) (Double.parseDouble(value.trim()) * 1000));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
