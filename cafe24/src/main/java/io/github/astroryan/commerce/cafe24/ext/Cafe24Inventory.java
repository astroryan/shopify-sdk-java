package io.github.astroryan.commerce.cafe24.ext;

import com.fasterxml.jackson.annotation.JsonIgnore;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.extension.InventoryExtension;

/**
 * What a Cafe24 inventory has beyond the unified level. Set on {@code SetInventory} or
 * {@code AdjustInventory}, each field that is not null is written with the quantity.
 *
 * @param safetyInventory      the stock level Cafe24 warns at
 * @param inventoryControlType when the stock is reduced: {@code A} on order, {@code B} on payment
 * @param displaySoldout       {@code "T"} to show the sold-out mark when the stock is used up
 */
public record Cafe24Inventory(Integer safetyInventory, String inventoryControlType, String displaySoldout)
    implements InventoryExtension {

    @Override
    @JsonIgnore
    public Platform platform() {
        return Platform.CAFE24;
    }
}
