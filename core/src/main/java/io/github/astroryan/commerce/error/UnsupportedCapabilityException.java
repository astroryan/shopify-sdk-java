package io.github.astroryan.commerce.error;

import io.github.astroryan.commerce.Platform;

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

    public String capability() {
        return capability;
    }
}
