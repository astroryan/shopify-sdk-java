package io.github.astroryan.commerce.api.standin;

/** Stand-in for {@code io.github.astroryan.commerce.error.ErrorKind}. */
public enum ErrorKind {
    AUTHENTICATION, REAUTHORIZATION_REQUIRED, PERMISSION, NOT_FOUND, VALIDATION, CONFLICT,
    RATE_LIMITED, STORE_UNAVAILABLE, SERVER, TRANSPORT, UNSUPPORTED
}
