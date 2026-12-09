package io.github.astroryan.commerce.model;

import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.InventoryExtension;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.util.Optional;

/**
 * The quantity of one variant at one location.
 *
 * @param locationId null on a platform that has no locations
 * @param tracked whether the platform counts inventory for this variant
 */
public record InventoryLevel(String productId, String variantId, String locationId, Integer available, Boolean tracked,
                             Extensions<InventoryExtension> extensions) {

    /** The record's text with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }

    public InventoryLevel {
        extensions = extensions == null ? Extensions.none() : extensions;
    }

    public <E extends PlatformExtension> Optional<E> extension(Class<E> type) {
        return extensions.get(type);
    }
}
