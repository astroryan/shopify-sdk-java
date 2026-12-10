package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.extension.PlatformExtension;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

/**
 * What the platform of a store supports. The table is fixed per adapter and is answered without a
 * request. A missing OAuth scope is not a capability question: it surfaces as a permission error
 * when the operation is called.
 */
public interface Capabilities {

    boolean supports(Capability capability);

    CapabilitySupport describe(Capability capability);

    /** Builds the fixed table of an adapter. */
    static Builder builder() {
        return new Builder();
    }

    final class Builder {

        private final Map<Capability, CapabilitySupport> table = new EnumMap<>(Capability.class);

        private Builder() {
        }

        public Builder supported(Capability... capabilities) {
            for (Capability capability : capabilities) {
                table.put(capability, CapabilitySupport.full());
            }
            return this;
        }

        /** Supported with a limit, which the note names. */
        public Builder limited(Capability capability, String note) {
            table.put(capability, CapabilitySupport.limited(note));
            return this;
        }

        public Builder requires(Capability capability, Class<? extends PlatformExtension> extension, String note) {
            table.put(capability, CapabilitySupport.requires(extension, note));
            return this;
        }

        public Builder unsupported(Capability capability, String note) {
            table.put(capability, CapabilitySupport.unsupported(note));
            return this;
        }

        /** @throws IllegalStateException when a capability has no row, so that no adapter leaves one undecided */
        public Capabilities build() {
            EnumSet<Capability> missing = EnumSet.allOf(Capability.class);
            missing.removeAll(table.keySet());
            if (!missing.isEmpty()) {
                throw new IllegalStateException("No row for " + missing);
            }
            Map<Capability, CapabilitySupport> rows = new EnumMap<>(table);
            return new Capabilities() {
                @Override
                public boolean supports(Capability capability) {
                    return rows.get(capability).supported();
                }

                @Override
                public CapabilitySupport describe(Capability capability) {
                    return rows.get(capability);
                }
            };
        }
    }
}
