package io.github.astroryan.commerce.error;

/** What went wrong, in terms a caller can act on, the same for every platform. */
public enum ErrorKind {
    AUTHENTICATION,
    REAUTHORIZATION_REQUIRED,
    /**
     * The platform refreshed a store's token and the application's token store failed to save the
     * new one. The stored token may no longer work (a platform that rotates refresh tokens has
     * revoked it): repair the store, or have the merchant authorize the app again.
     */
    TOKEN_NOT_SAVED,
    PERMISSION,
    NOT_FOUND,
    VALIDATION,
    CONFLICT,
    RATE_LIMITED,
    STORE_UNAVAILABLE,
    SERVER,
    TRANSPORT,
    /**
     * An operation that is several writes on the platform did the first and not the rest, or cannot
     * tell which resource it made. {@code CommerceException.resourceId()} is the ID of what was
     * written. Calling the operation again would write it a second time: read that resource and
     * finish or undo the work instead.
     */
    PARTIAL_WRITE,
    UNSUPPORTED;

    /**
     * The kind an HTTP error status stands for when the platform's error body says nothing more
     * specific. 402 and 423 mean that the store itself is unavailable (unpaid, locked).
     */
    public static ErrorKind ofHttpStatus(int status) {
        if (status >= 500) {
            return SERVER;
        }
        return switch (status) {
            case 401 -> AUTHENTICATION;
            case 402, 423 -> STORE_UNAVAILABLE;
            case 403 -> PERMISSION;
            case 404 -> NOT_FOUND;
            case 409 -> CONFLICT;
            case 429 -> RATE_LIMITED;
            default -> VALIDATION;
        };
    }
}
