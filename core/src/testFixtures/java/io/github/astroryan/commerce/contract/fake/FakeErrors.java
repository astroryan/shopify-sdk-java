package io.github.astroryan.commerce.contract.fake;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;

import java.util.List;

/**
 * The only place of the fake adapter that constructs the SDK's exceptions. An adapter builds the
 * same three failures the same way.
 */
final class FakeErrors {

    private FakeErrors() {
    }

    static CommerceException unsupported(StoreRef store, Capability capability, String note) {
        return new UnsupportedCapabilityException(store.platform(), capability,
                capability + " is not supported on " + store.platform() + ": " + note);
    }

    /** The builder returns a {@code ValidationException} for the kind {@code VALIDATION}. */
    static CommerceException validation(StoreRef store, String field, String message) {
        return CommerceException.builder(ErrorKind.VALIDATION, field + ": " + message).store(store)
                .fieldErrors(List.of(new FieldError(field, message, null))).build();
    }

    static CommerceException notFound(StoreRef store, String what) {
        return CommerceException.builder(ErrorKind.NOT_FOUND, what + " does not exist").store(store).build();
    }
}
