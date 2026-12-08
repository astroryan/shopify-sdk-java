package io.github.astroryan.commerce.api.standin;

import java.util.List;

/**
 * Stand-in for {@code io.github.astroryan.commerce.error.CommerceException}. The accessors are those
 * of design section 3.6; the constructor is this stand-in's own.
 */
public class CommerceException extends RuntimeException {

    private final StoreRef store;
    private final ErrorKind kind;
    private final List<FieldError> fieldErrors;

    public CommerceException(StoreRef store, ErrorKind kind, String message, List<FieldError> fieldErrors) {
        super(message);
        this.store = store;
        this.kind = kind;
        this.fieldErrors = List.copyOf(fieldErrors);
    }

    public Platform platform() {
        return store == null ? null : store.platform();
    }

    public StoreRef store() {
        return store;
    }

    public ErrorKind kind() {
        return kind;
    }

    public int httpStatus() {
        return 0;
    }

    public String platformCode() {
        return null;
    }

    public String requestId() {
        return null;
    }

    public List<FieldError> fieldErrors() {
        return fieldErrors;
    }

    public String rawBody() {
        return null;
    }
}
