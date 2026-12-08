package io.github.astroryan.commerce.api.standin;

import java.util.List;

/**
 * Stand-in for {@code io.github.astroryan.commerce.error.UnsupportedCapabilityException}. As on T1a's
 * branch it takes the capability name as a string; the overload that takes a
 * {@code Capability} is added after the merge.
 */
public class UnsupportedCapabilityException extends CommerceException {

    private final String capability;

    public UnsupportedCapabilityException(StoreRef store, String capability, String message) {
        super(store, ErrorKind.UNSUPPORTED, message, List.of());
        this.capability = capability;
    }

    public String capability() {
        return capability;
    }
}
