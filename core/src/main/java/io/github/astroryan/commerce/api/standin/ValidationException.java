package io.github.astroryan.commerce.api.standin;

import java.util.List;

/** Stand-in for {@code io.github.astroryan.commerce.error.ValidationException}. */
public class ValidationException extends CommerceException {

    public ValidationException(StoreRef store, String message, List<FieldError> fieldErrors) {
        super(store, ErrorKind.VALIDATION, message, fieldErrors);
    }
}
