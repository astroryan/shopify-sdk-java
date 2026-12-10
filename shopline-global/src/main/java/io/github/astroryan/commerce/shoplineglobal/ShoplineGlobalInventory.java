package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.InventoryOperations;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Location;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.InventoryApi.AdjustTheInventoryQuantityRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.InventoryApi.GetInventoryQuantitiesRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.InventoryApi.SetTheInventoryQuantityRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductVariantApi.GetAProductVariantRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.AdjustTheInventoryQuantityBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetAProductVariantResponseVariant;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.SetTheInventoryQuantityBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.SetTheInventoryQuantityResponseInventoryLevel;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Inventory on Admin REST. SHOPLINE global keeps a quantity per inventory item and location, and the
 * inventory item is named by the variant. So every operation on a variant makes two requests: the variant
 * ({@code GET /products/variants/{variant_id}.json}, for {@code inventory_item_id} and whether its stock is
 * tracked), then the inventory call. Only the second one writes.
 */
final class ShoplineGlobalInventory implements InventoryOperations {

    private final ShoplineGlobalContext context;

    ShoplineGlobalInventory(ShoplineGlobalContext context) {
        this.context = context;
    }

    /**
     * Two requests. It fails with {@code NOT_FOUND} when the product has no such variant: no levels would read
     * as "stocked nowhere".
     */
    @Override
    public Flux<InventoryLevel> get(String productId, String variantId) {
        return context.flux(Capability.INVENTORY_GET, () -> variant(productId, variantId)
            .flatMapMany(variant -> context.api.inventory()
                .getInventoryQuantities(GetInventoryQuantitiesRequest.builder().inventoryItemIds(variant.getInventoryItemId()).build())
                .flatMapIterable(response -> response.getInventoryLevels() == null ? List.of() : response.getInventoryLevels())
                .map(level -> level(level, variant))));
    }

    /**
     * Two requests. {@code locationId} is required: SHOPLINE global has no quantity without a location. The
     * write is never sent again after an HTTP 5xx; read the levels to find out whether it was processed.
     */
    @Override
    public Mono<InventoryLevel> set(String productId, String variantId, SetInventory request) {
        return context.mono(Capability.INVENTORY_SET, () -> {
            context.reportIgnored(request.extensions());
            context.reportIgnored(request.scope());
            require("locationId", request.locationId());
            require("quantity", request.quantity());
            return variant(productId, variantId).flatMap(variant -> context.api.inventory()
                .setTheInventoryQuantity(SetTheInventoryQuantityRequest.builder().body(SetTheInventoryQuantityBody.builder()
                    .inventoryItemId(variant.getInventoryItemId())
                    .locationId(request.locationId())
                    .available(request.quantity().longValue())
                    .build()).build())
                .map(response -> level(response.getInventoryLevel(), variant)));
        });
    }

    /**
     * Two requests. {@code locationId} is required. The write is never sent again after an HTTP 5xx, because
     * a second adjustment would count twice; read the levels to find out whether it was processed.
     */
    @Override
    public Mono<InventoryLevel> adjust(String productId, String variantId, AdjustInventory request) {
        return context.mono(Capability.INVENTORY_ADJUST, () -> {
            context.reportIgnored(request.extensions());
            context.reportIgnored(request.scope());
            require("locationId", request.locationId());
            require("delta", request.delta());
            return variant(productId, variantId).flatMap(variant -> context.api.inventory()
                .adjustTheInventoryQuantity(AdjustTheInventoryQuantityRequest.builder().body(AdjustTheInventoryQuantityBody.builder()
                    .inventoryItemId(variant.getInventoryItemId())
                    .locationId(request.locationId())
                    .availableAdjustment(request.delta().longValue())
                    .build()).build())
                // The level of "adjust" is a class of its own that differs in the name of one time field
                .map(response -> level(context.mapper.convertValue(response.getInventoryLevel(),
                    SetTheInventoryQuantityResponseInventoryLevel.class), variant)));
        });
    }

    @Override
    public Flux<Location> locations() {
        return context.flux(Capability.LOCATION_LIST, () -> context.api.location().getLocations()
            .flatMapIterable(response -> response.getLocations() == null ? List.of() : response.getLocations())
            .map(location -> new Location(location.getId(), location.getName())));
    }

    // The variant, when it is one of the product: the path of this operation does not name the product
    private Mono<GetAProductVariantResponseVariant> variant(String productId, String variantId) {
        return context.api.productVariant().getAProductVariant(GetAProductVariantRequest.builder().variantId(variantId).build())
            .flatMap(response -> response.getVariant() == null || !productId.equals(response.getVariant().getProductId())
                ? Mono.error(context.notFound("Variant " + variantId + " of product " + productId))
                : Mono.just(response.getVariant()));
    }

    private InventoryLevel level(SetTheInventoryQuantityResponseInventoryLevel level, GetAProductVariantResponseVariant variant) {
        return new InventoryLevel(variant.getProductId(), variant.getId(), level.getLocationId(),
            level.getAvailable() == null ? null : Math.toIntExact(level.getAvailable()), variant.getInventoryTracker(), null);
    }

    private void require(String field, Object value) {
        if (value == null) {
            throw context.invalid(field, "is required on SHOPLINE global");
        }
    }
}
