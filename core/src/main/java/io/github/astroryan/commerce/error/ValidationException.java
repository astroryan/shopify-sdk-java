package io.github.astroryan.commerce.error;

/**
 * The request was rejected for what it contains: by the platform, or by an adapter before
 * anything was sent. {@link #fieldErrors()} names the fields when they are known.
 */
public class ValidationException extends CommerceException {

    protected ValidationException(Builder builder) {
        super(builder);
    }
}
