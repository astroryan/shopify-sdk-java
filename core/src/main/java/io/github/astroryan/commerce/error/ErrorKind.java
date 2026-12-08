package io.github.astroryan.commerce.error;

/** What went wrong, in terms a caller can act on, the same for every platform. */
public enum ErrorKind {
    AUTHENTICATION,
    REAUTHORIZATION_REQUIRED,
    PERMISSION,
    NOT_FOUND,
    VALIDATION,
    CONFLICT,
    RATE_LIMITED,
    STORE_UNAVAILABLE,
    SERVER,
    TRANSPORT,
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
