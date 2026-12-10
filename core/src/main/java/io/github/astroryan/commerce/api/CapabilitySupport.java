package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.extension.PlatformExtension;

import java.util.Objects;
import java.util.Optional;

/** What one platform offers for one {@link Capability}. */
public final class CapabilitySupport {

    private final boolean supported;
    private final String note;
    private final Class<? extends PlatformExtension> requiredExtension;

    private CapabilitySupport(boolean supported, String note, Class<? extends PlatformExtension> requiredExtension) {
        this.supported = supported;
        this.note = note;
        this.requiredExtension = requiredExtension;
    }

    /** Supported without a limit. */
    public static CapabilitySupport full() {
        return new CapabilitySupport(true, null, null);
    }

    /** Supported with a limit, which the note names. */
    public static CapabilitySupport limited(String note) {
        return new CapabilitySupport(true, Objects.requireNonNull(note, "note"), null);
    }

    /** Supported when the request carries the extension; the note names the required field. */
    public static CapabilitySupport requires(Class<? extends PlatformExtension> extension, String note) {
        return new CapabilitySupport(true, Objects.requireNonNull(note, "note"), Objects.requireNonNull(extension, "extension"));
    }

    /** Unsupported; the note says what to use instead. */
    public static CapabilitySupport unsupported(String note) {
        return new CapabilitySupport(false, Objects.requireNonNull(note, "note"), null);
    }

    public boolean supported() {
        return supported;
    }

    /** The limit, the required field or what to use instead; null when there is nothing to say. */
    public String note() {
        return note;
    }

    /** The extension class a request of this operation must carry. */
    public Optional<Class<? extends PlatformExtension>> requiredExtension() {
        return Optional.ofNullable(requiredExtension);
    }

    @Override
    public String toString() {
        return (supported ? "supported" : "unsupported")
                + (requiredExtension == null ? "" : ", requires " + requiredExtension.getSimpleName())
                + (note == null ? "" : ": " + note);
    }
}
