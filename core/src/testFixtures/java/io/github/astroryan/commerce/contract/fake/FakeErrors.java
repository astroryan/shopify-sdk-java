package io.github.astroryan.commerce.contract.fake;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.standin.CommerceException;
import io.github.astroryan.commerce.api.standin.ErrorKind;
import io.github.astroryan.commerce.api.standin.FieldError;
import io.github.astroryan.commerce.api.standin.StoreRef;
import io.github.astroryan.commerce.api.standin.UnsupportedCapabilityException;
import io.github.astroryan.commerce.api.standin.ValidationException;

import java.util.List;

/**
 * The only place of the fake adapter that constructs the SDK's exceptions, so that it is the only
 * place to change when the stand-in exceptions are replaced by those of the core runtime.
 */
final class FakeErrors {

    private FakeErrors() {
    }

    static CommerceException unsupported(StoreRef store, Capability capability, String note) {
        return new UnsupportedCapabilityException(store, capability.name(),
                capability + " is not supported on " + store.platform() + ": " + note);
    }

    static CommerceException validation(StoreRef store, String field, String message) {
        return new ValidationException(store, field + ": " + message, List.of(new FieldError(field, message, null)));
    }

    static CommerceException notFound(StoreRef store, String what) {
        return new CommerceException(store, ErrorKind.NOT_FOUND, what + " does not exist", List.of());
    }
}
