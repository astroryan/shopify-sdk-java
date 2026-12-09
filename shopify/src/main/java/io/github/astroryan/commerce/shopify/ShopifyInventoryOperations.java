package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.InventoryOperations;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.InventoryExtension;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Location;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryAdjustQuantitiesInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryAdjustmentGroup;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryChangeInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryItem;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryQuantityInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventorySetQuantitiesInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductVariant;
import io.github.astroryan.commerce.shopify.ext.ShopifyInventory;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;

/**
 * Inventory. Shopify keeps a quantity per inventory item and location, and the unified API names a
 * variant, so {@code set} and {@code adjust} are two requests: the variant is read for its inventory
 * item, then the quantity is written. Nothing is written when the read fails.
 *
 * <p>Both writes carry an idempotency key ({@code @idempotent}), so the pipeline sends them again after
 * an HTTP 5xx and Shopify applies them once. The key is new for every call unless the request has
 * {@code ShopifyInventory.idempotencyKey(..)}: a caller that calls again after a failure passes the
 * key of the first call.
 *
 * <p>Both writes carry {@code changeFromQuantity}, which Shopify requires on the wire: the quantity of
 * {@code ShopifyInventory.changeFromQuantity(..)} when the caller gives one, and Shopify then refuses
 * the write if the location holds another quantity; otherwise an explicit {@code null}, which asks
 * for no comparison.
 */
final class ShopifyInventoryOperations implements InventoryOperations {

    /** The quantity the unified API reads and writes, of the names Shopify keeps per item and location. */
    static final String AVAILABLE = "available";
    /** One of the reasons Shopify accepts for a change of a quantity. */
    static final String REASON = "correction";
    /**
     * The field of both quantity inputs that holds the quantity expected before the change. The schema of
     * 2026-10 says of it: "This field is mandatory - you must explicitly pass in a value (even if it's null), or
     * else you will get an error." It is therefore always sent: the caller's expected quantity, or an explicit null.
     */
    static final String CHANGE_FROM_QUANTITY = "changeFromQuantity";

    private final ShopifyCommerceClient client;

    ShopifyInventoryOperations(ShopifyCommerceClient client) {
        this.client = client;
    }

    @Override
    public Flux<InventoryLevel> get(String productId, String variantId) {
        return client.callMany(Capability.INVENTORY_GET, () -> variant(productId, variantId, true)
            .flatMapIterable(variant -> {
                InventoryItem item = variant.inventoryItem();
                return item.inventoryLevels().nodes().stream().map(level -> new InventoryLevel(productId, variantId,
                    level.location() != null ? level.location().id() : null,
                    level.quantities() == null ? null : level.quantities().stream()
                        .filter(quantity -> AVAILABLE.equals(quantity.name())).map(quantity -> quantity.quantity()).findFirst().orElse(null),
                    item.tracked(), extension(item))).toList();
            }));
    }

    @Override
    public Mono<InventoryLevel> set(String productId, String variantId, SetInventory request) {
        return client.call(Capability.INVENTORY_SET, () -> {
            String key = key(request.extensions());
            client.ignoreForeign(request.scope());
            requireLocation(request.locationId());
            if (request.quantity() == null) {
                throw client.invalid("quantity", "is required");
            }
            Integer expected = changeFromQuantity(request.extensions());
            return variant(productId, variantId, false).flatMap(variant -> {
                InventoryItem item = variant.inventoryItem();
                InventoryQuantityInput.Builder quantity = InventoryQuantityInput.builder().inventoryItemId(item.id())
                    .locationId(request.locationId()).quantity(request.quantity());
                InventorySetQuantitiesInput input = InventorySetQuantitiesInput.builder().name(AVAILABLE).reason(REASON)
                    .quantities(List.of((expected != null ? quantity.changeFromQuantity(expected)
                        : quantity.sentAsNull(CHANGE_FROM_QUANTITY)).build()))
                    .build();
                return client.execute(AdminMutations.inventorySetQuantities(input).idempotent(key)
                        .select(payload -> payload.inventoryAdjustmentGroup(ShopifyInventoryOperations::changes)))
                    // Shopify reports no change when the quantity was already the one that was set
                    .thenReturn(new InventoryLevel(productId, variantId, request.locationId(), request.quantity(),
                        item.tracked(), extension(item)));
            });
        });
    }

    @Override
    public Mono<InventoryLevel> adjust(String productId, String variantId, AdjustInventory request) {
        return client.call(Capability.INVENTORY_ADJUST, () -> {
            String key = key(request.extensions());
            client.ignoreForeign(request.scope());
            requireLocation(request.locationId());
            if (request.delta() == null) {
                throw client.invalid("delta", "is required");
            }
            Integer expected = changeFromQuantity(request.extensions());
            return variant(productId, variantId, false).flatMap(variant -> {
                InventoryItem item = variant.inventoryItem();
                InventoryChangeInput.Builder change = InventoryChangeInput.builder().delta(request.delta())
                    .inventoryItemId(item.id()).locationId(request.locationId());
                InventoryAdjustQuantitiesInput input = InventoryAdjustQuantitiesInput.builder().name(AVAILABLE).reason(REASON)
                    .changes(List.of((expected != null ? change.changeFromQuantity(expected)
                        : change.sentAsNull(CHANGE_FROM_QUANTITY)).build()))
                    .build();
                return client.execute(AdminMutations.inventoryAdjustQuantities(input).idempotent(key)
                        .select(payload -> payload.inventoryAdjustmentGroup(ShopifyInventoryOperations::changes)))
                    .map(payload -> new InventoryLevel(productId, variantId, request.locationId(),
                        quantityAfter(payload.inventoryAdjustmentGroup()), item.tracked(), extension(item)));
            });
        });
    }

    @Override
    public Flux<Location> locations() {
        return client.callMany(Capability.LOCATION_LIST, () -> client.all(AdminQueries.locations()
                .select(location -> location.id().name()))
            .map(location -> new Location(location.id(), location.name())));
    }

    /** The variant with its inventory item, and with the item's levels when asked for; it must be the product's. */
    private Mono<ProductVariant> variant(String productId, String variantId, boolean levels) {
        String what = "variant " + variantId + " of product " + productId;
        return client.required(client.execute(AdminQueries.productVariant(variantId).select(variant -> variant.id()
                .product(product -> product.id())
                .inventoryItem(item -> {
                    item.id().tracked();
                    if (levels) {
                        item.inventoryLevels(ShopifyPageLimits.INVENTORY_LEVELS, level -> level.id()
                            .location(location -> location.id())
                            .quantities(List.of(AVAILABLE), quantity -> quantity.name().quantity()));
                    }
                }))), what)
            .flatMap(variant -> variant.product() != null && productId.equals(variant.product().id())
                ? Mono.just(variant) : Mono.error(client.notFound(what)));
    }

    private static void changes(InventoryAdjustmentGroup.Selection group) {
        group.id().changes(change -> change.name().delta().quantityAfterChange());
    }

    // null when Shopify does not report it
    private static Integer quantityAfter(InventoryAdjustmentGroup group) {
        return group == null || group.changes() == null ? null : group.changes().stream()
            .filter(change -> AVAILABLE.equals(change.name())).map(change -> change.quantityAfterChange())
            .findFirst().orElse(null);
    }

    // The quantity the caller expects before the change, or null for no comparison. The extension was already
    // selected for the key, so a foreign one is not reported a second time
    private static Integer changeFromQuantity(Extensions<InventoryExtension> extensions) {
        return extensions.select(Platform.SHOPIFY, ShopifyInventory.class, (platform, type) -> { })
            .map(ShopifyInventory::changeFromQuantity).orElse(null);
    }

    private String key(Extensions<InventoryExtension> extensions) {
        String key = extensions.select(Platform.SHOPIFY, ShopifyInventory.class, client.ignored)
            .map(ShopifyInventory::idempotencyKey).orElse(null);
        return key != null && !key.isBlank() ? key : client.idempotencyKeys.get();
    }

    private void requireLocation(String locationId) {
        if (locationId == null || locationId.isBlank()) {
            throw client.invalid("locationId", "is required: Shopify keeps a quantity per location");
        }
    }

    private static Extensions<InventoryExtension> extension(InventoryItem item) {
        return Extensions.of(List.of(new ShopifyInventory(null, item.id(), null)));
    }
}
