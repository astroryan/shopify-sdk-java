package io.github.astroryan.commerce.error;

/**
 * One rejected field of a request.
 *
 * @param field the field as the platform or the adapter names it; null when the error has no field
 * @param code  the platform's code as sent; null when there is none
 */
public record FieldError(String field, String message, String code) {
}
