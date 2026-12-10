package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.InventoryExtension;
import io.github.astroryan.commerce.extension.RequestScopeExtension;

/**
 * Replaces the quantity of a variant at one location.
 *
 * @param locationId the {@code locationId} of the {@link InventoryLevel} to change. Some platforms
 *                   require it, and a platform without locations rejects a value
 * @param quantity the new quantity
 */
public record SetInventory(String locationId, Integer quantity, Extensions<InventoryExtension> extensions,
                           Extensions<RequestScopeExtension> scope) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public SetInventory {
        extensions = extensions == null ? Extensions.none() : extensions;
        scope = scope == null ? Extensions.none() : scope;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {

        private String locationId;
        private Integer quantity;
        private Extensions<InventoryExtension> extensions = Extensions.none();
        private Extensions<RequestScopeExtension> scope = Extensions.none();

        private Builder() {
        }

        public Builder locationId(String locationId) {
            this.locationId = locationId;
            return this;
        }

        public Builder quantity(Integer quantity) {
            this.quantity = quantity;
            return this;
        }

        /** @throws IllegalArgumentException when an extension of the same platform was already added */
        public Builder extension(InventoryExtension extension) {
            this.extensions = extensions.with(extension);
            return this;
        }

        /** @throws IllegalArgumentException when a scope extension of the same platform was already added */
        public Builder scope(RequestScopeExtension scope) {
            this.scope = this.scope.with(scope);
            return this;
        }

        public SetInventory build() {
            return new SetInventory(locationId, quantity, extensions, scope);
        }
    }
}
