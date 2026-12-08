package io.github.astroryan.commerce.error;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;

/**
 * The platform cannot do what was asked. Nothing was sent.
 */
public class UnsupportedCapabilityException extends CommerceException {

    private final String capability;

    /**
     * @param capability the name of the unsupported capability, for example {@code WEBHOOK_SUBSCRIBE}
     * @param message    what is unsupported and what to use instead
     */
    public UnsupportedCapabilityException(Platform platform, String capability, String message) {
        super(CommerceException.builder(ErrorKind.UNSUPPORTED, message).platform(platform));
        this.capability = capability;
    }

    /**
     * @param capability the unsupported operation of the unified API; a filter the platform cannot
     *                   apply is refused with the capability of its operation
     * @param message    what is unsupported and what to use instead
     */
    public UnsupportedCapabilityException(Platform platform, Capability capability, String message) {
        this(platform, capability.name(), message);
    }

    /** The name of the unsupported capability; for the unified API it is the name of a {@link Capability}. */
    public String capability() {
        return capability;
    }
}
