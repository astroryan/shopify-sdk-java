package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Location;
import io.github.astroryan.commerce.model.SetInventory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface InventoryOperations {

    /**
     * The levels of one variant, one per location; one level without a location on a platform that has none.
     * It fails with kind {@code NOT_FOUND} when the variant does not exist: no levels means "stocked nowhere".
     */
    Flux<InventoryLevel> get(String productId, String variantId);

    /** Replaces the quantity at one location and returns the new level. */
    Mono<InventoryLevel> set(String productId, String variantId, SetInventory request);

    /** Changes the quantity at one location by a difference and returns the new level. */
    Mono<InventoryLevel> adjust(String productId, String variantId, AdjustInventory request);

    Flux<Location> locations();
}
