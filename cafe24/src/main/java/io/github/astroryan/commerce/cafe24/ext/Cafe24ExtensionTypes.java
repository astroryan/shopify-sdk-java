package io.github.astroryan.commerce.cafe24.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.ExtensionTypes;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.util.List;

/** Tells the SDK's mapper which class reads the {@code "cafe24"} extension of each entity. */
public final class Cafe24ExtensionTypes implements ExtensionTypes {

    @Override
    public Platform platform() {
        return Platform.CAFE24;
    }

    @Override
    public List<Class<? extends PlatformExtension>> types() {
        return List.of(Cafe24Product.class, Cafe24Variant.class, Cafe24Inventory.class, Cafe24Order.class,
            Cafe24OrderLine.class, Cafe24Fulfillment.class, Cafe24Customer.class, Cafe24Shop.class);
    }
}
