package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.standin.Platform;
import io.github.astroryan.commerce.extension.ProductExtension;

/** A product extension of a platform other than the one under test. */
public record ForeignExtension(Platform platform) implements ProductExtension {

    /** An extension of some platform that is not {@code target}. */
    public static ForeignExtension notOf(Platform target) {
        for (Platform platform : Platform.values()) {
            if (platform != target) {
                return new ForeignExtension(platform);
            }
        }
        throw new IllegalStateException("there is only one platform");
    }
}
