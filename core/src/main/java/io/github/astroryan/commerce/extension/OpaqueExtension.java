package io.github.astroryan.commerce.extension;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.model.DiagnosticText;

import java.util.Objects;

/**
 * An extension that was read from the SDK's JSON form while the module of its platform was not on
 * the classpath. It keeps the JSON tree and is written back unchanged.
 */
public record OpaqueExtension(Platform platform, JsonNode json)
        implements ProductExtension, VariantExtension, InventoryExtension, OrderExtension, OrderLineExtension,
        FulfillmentExtension, CustomerExtension, RequestScopeExtension {

    public OpaqueExtension {
        Objects.requireNonNull(platform, "platform");
        Objects.requireNonNull(json, "json");
    }

    /** The JSON with the addresses in it cut down to scheme, host and path ({@link DiagnosticText}). */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }
}
