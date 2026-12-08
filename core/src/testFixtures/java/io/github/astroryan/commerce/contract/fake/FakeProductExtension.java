package io.github.astroryan.commerce.contract.fake;

import io.github.astroryan.commerce.api.standin.Platform;
import io.github.astroryan.commerce.extension.ProductExtension;

/** The fake platform's product extension; {@code supplyCode} is required on create in the restricted profile. */
public record FakeProductExtension(Platform platform, String supplyCode) implements ProductExtension {
}
