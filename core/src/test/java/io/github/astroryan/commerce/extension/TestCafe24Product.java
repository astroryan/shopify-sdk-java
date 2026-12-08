package io.github.astroryan.commerce.extension;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.github.astroryan.commerce.api.standin.Platform;

import java.math.BigDecimal;

/** Shaped like the Cafe24 product extension of the design; declared by {@link TestExtensionTypes}. */
public record TestCafe24Product(@JsonFormat(shape = JsonFormat.Shape.STRING) BigDecimal supplyPrice,
                                String productCode) implements ProductExtension {

    @Override
    public Platform platform() {
        return Platform.CAFE24;
    }
}
