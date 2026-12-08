package io.github.astroryan.commerce.extension;

import io.github.astroryan.commerce.api.standin.Platform;

/** Shaped like the Cafe24 shop number of the design; declared by {@link TestExtensionTypes}. */
public record TestCafe24Shop(int shopNo) implements RequestScopeExtension {

    @Override
    public Platform platform() {
        return Platform.CAFE24;
    }
}
