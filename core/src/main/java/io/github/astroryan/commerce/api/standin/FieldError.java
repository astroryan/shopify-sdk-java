package io.github.astroryan.commerce.api.standin;

/** Stand-in for {@code io.github.astroryan.commerce.error.FieldError}. */
public record FieldError(String field, String message, String code) {
}
