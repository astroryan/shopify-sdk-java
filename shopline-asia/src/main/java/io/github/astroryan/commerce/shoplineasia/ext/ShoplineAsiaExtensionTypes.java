package io.github.astroryan.commerce.shoplineasia.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.ExtensionTypes;
import io.github.astroryan.commerce.extension.PlatformExtension;

import java.util.List;

/** Declares the extension classes of SHOPLINE Asia, so that the SDK's JSON form is read back into them. */
public final class ShoplineAsiaExtensionTypes implements ExtensionTypes {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }

    @Override
    public List<Class<? extends PlatformExtension>> types() {
        return List.of(ShoplineAsiaProduct.class, ShoplineAsiaVariant.class, ShoplineAsiaInventory.class,
            ShoplineAsiaOrder.class, ShoplineAsiaOrderLine.class, ShoplineAsiaFulfillment.class,
            ShoplineAsiaCustomer.class);
    }
}
