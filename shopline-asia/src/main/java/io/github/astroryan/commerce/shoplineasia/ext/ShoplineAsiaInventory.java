package io.github.astroryan.commerce.shoplineasia.ext;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.InventoryExtension;

import java.math.BigDecimal;

/**
 * What SHOPLINE Asia reports with a quantity. Both fields are read only, and both are null on the
 * level that {@code inventory().set} and {@code adjust} return: the platform's answer to a
 * quantity update does not carry them.
 *
 * @param lockedInventoryCount units held by orders that are not shipped yet
 * @param outOfStockOrderable  whether the product can be ordered at quantity zero
 */
public record ShoplineAsiaInventory(BigDecimal lockedInventoryCount, Boolean outOfStockOrderable)
    implements InventoryExtension {

    @Override
    public Platform platform() {
        return Platform.SHOPLINE_ASIA;
    }
}
