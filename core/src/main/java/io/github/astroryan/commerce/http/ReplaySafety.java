package io.github.astroryan.commerce.http;

/**
 * Whether a call may be sent a second time when it is unknown whether the platform processed the
 * first one. Every call carries one of the two values.
 */
public enum ReplaySafety {

    /** A read, or a write with an idempotency key: the platform drops the duplicate. */
    SAFE,
    /** Every other write. */
    UNSAFE;

    /** REST: {@code GET} and {@code HEAD} are reads. */
    public static ReplaySafety ofHttpMethod(String method) {
        return "GET".equalsIgnoreCase(method) || "HEAD".equalsIgnoreCase(method) ? SAFE : UNSAFE;
    }
}
