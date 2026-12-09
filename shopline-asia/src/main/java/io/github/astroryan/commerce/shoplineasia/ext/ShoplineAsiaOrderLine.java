package io.github.astroryan.commerce.shoplineasia.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.OrderLineExtension;

import java.util.Map;

/**
 * What a line of a SHOPLINE Asia order has beyond the unified {@code OrderLine}. Read only.
 *
 * @param itemType          {@code Product}, {@code AddonProduct}, {@code Gift} or {@code CustomProduct}
 * @param titleTranslations the title in every language the order holds; the unified {@code title}
 *                          is the one of the store's default language
 */
public record ShoplineAsiaOrderLine(String itemType, Map<String, String> titleTranslations)
    implements OrderLineExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }
}
