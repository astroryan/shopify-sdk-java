package io.github.astroryan.commerce.shoplineglobal.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.ExtensionTypes;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.util.List;

/**
 * The extension classes of SHOPLINE global, so that the SDK's JSON form of a unified entity is read back into
 * them. Named in {@code META-INF/services/io.github.astroryan.commerce.extension.ExtensionTypes}.
 */
public final class ShoplineGlobalExtensionTypes implements ExtensionTypes {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_GLOBAL;
    }

    @Override
    public List<Class<? extends PlatformExtension>> types() {
        return List.of(ShoplineGlobalProduct.class, ShoplineGlobalVariant.class, ShoplineGlobalOrder.class,
            ShoplineGlobalFulfillment.class, ShoplineGlobalCustomer.class);
    }
}
