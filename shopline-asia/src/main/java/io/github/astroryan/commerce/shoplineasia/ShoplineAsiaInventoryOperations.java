package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.InventoryOperations;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.InventoryExtension;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Location;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaInventory;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPaging;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPagingLimits;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.UpdateProductQuantityRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.UpdateProductVariationQuantityRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.WarehousesApi.GetWarehousesRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Product;
import io.github.astroryan.commerce.shoplineasia.openapi.model.ProductVariation;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateGiftQuantityBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Warehouse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.util.List;

/**
 * Inventory of a SHOPLINE Asia store, as the one quantity the platform keeps for a variation or a
 * product without variations: the total of all warehouses. The level has no {@code locationId},
 * and a request that names one is refused. The quantity per warehouse is read and written with
 * the native {@code getProductStocks} and {@code updateProductStocks}; the IDs are those of
 * {@link #locations()}.
 *
 * <p>{@code adjust} is the platform's own difference ({@code replace: false}), so it is one
 * request and safe against a concurrent sale. No write is sent again after a server error or a
 * lost connection: read the level before repeating an adjustment.
 */
final class ShoplineAsiaInventoryOperations implements InventoryOperations {

    private final ShoplineAsiaSupport support;
    private final ShoplineAsiaProductOperations products;

    ShoplineAsiaInventoryOperations(ShoplineAsiaSupport support, ShoplineAsiaProductOperations products) {
        this.support = support;
        this.products = products;
    }

    /** One level, read from the product. */
    @Override
    public Flux<InventoryLevel> get(String productId, String variantId) {
        return support.callMany(Capability.INVENTORY_GET, () -> products.read(productId).map(product -> {
            boolean tracked = !Boolean.TRUE.equals(product.getUnlimitedQuantity());
            if (ShoplineAsiaProductMapper.hasNoVariations(product) && product.getId().equals(variantId)) {
                return level(productId, variantId, product.getQuantity(), tracked, product.getLockedInventoryCount(), product);
            }
            ProductVariation variation = ShoplineAsiaProductMapper.hasNoVariations(product) ? null
                : product.getVariations().stream().filter(candidate -> variantId.equals(candidate.getId())).findFirst()
                    .orElse(null);
            if (variation == null) {
                throw support.notFound("variant " + variantId + " of product " + productId);
            }
            return level(productId, variantId, variation.getQuantity(), tracked, variation.getLockedInventoryCount(), product);
        }).flux());
    }

    @Override
    public Mono<InventoryLevel> set(String productId, String variantId, SetInventory request) {
        return support.call(Capability.INVENTORY_SET, () -> {
            check(request.extensions(), request.locationId());
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (request.quantity() == null) {
                throw support.invalid("quantity", "is required");
            }
            return write(productId, variantId, request.quantity(), true);
        });
    }

    @Override
    public Mono<InventoryLevel> adjust(String productId, String variantId, AdjustInventory request) {
        return support.call(Capability.INVENTORY_ADJUST, () -> {
            check(request.extensions(), request.locationId());
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (request.delta() == null) {
                throw support.invalid("delta", "is required");
            }
            return write(productId, variantId, request.delta(), false);
        });
    }

    /** The warehouses, paged by {@code previous_id}. */
    @Override
    public Flux<Location> locations() {
        return support.callMany(Capability.LOCATION_LIST, () -> ShoplineAsiaPaging.<Warehouse>all(
                ShoplineAsiaPagingLimits.MAX_PER_PAGE,
                (previousId, perPage) -> support.api.warehouses()
                    .getWarehouses(GetWarehousesRequest.builder().previousId(previousId).perPage(perPage).build())
                    .map(response -> response.getItems() == null ? List.<Warehouse>of() : response.getItems()),
                Warehouse::getId)
            .map(warehouse -> new Location(warehouse.getId(), warehouse.getName())));
    }

    private void check(Extensions<InventoryExtension> extensions, String locationId) {
        // The extension has only fields the platform reports, so one of this platform changes nothing
        extensions.select(Platform.SHOPLINE_ASIA, ShoplineAsiaInventory.class, support.ignored);
        if (locationId != null) {
            throw support.invalid("locationId", "the unified quantity of SHOPLINE Asia is the total of all warehouses; "
                + "write one warehouse with the native updateProductStocks");
        }
    }

    /** The quantity endpoints answer with the new quantity; whether inventory is tracked is not in the answer. */
    private Mono<InventoryLevel> write(String productId, String variantId, int quantity, boolean replace) {
        UpdateGiftQuantityBody body = UpdateGiftQuantityBody.builder().quantity(BigDecimal.valueOf(quantity))
            .replace(replace).build();
        return variantId != null && variantId.equals(productId)
            ? support.api.products()
                .updateProductQuantity(UpdateProductQuantityRequest.builder().id(productId).body(body).build())
                .map(answer -> written(productId, variantId, answer.getQuantity()))
            : support.api.products()
                .updateProductVariationQuantity(UpdateProductVariationQuantityRequest.builder().productId(productId)
                    .id(variantId).body(body).build())
                .map(answer -> written(productId, variantId, answer.getQuantity()));
    }

    private static InventoryLevel written(String productId, String variantId, BigDecimal quantity) {
        return new InventoryLevel(productId, variantId, null, ShoplineAsiaSupport.whole(quantity), null,
            extension(null, null));
    }

    private static InventoryLevel level(String productId, String variantId, BigDecimal quantity, boolean tracked,
                                        BigDecimal locked, Product product) {
        return new InventoryLevel(productId, variantId, null, ShoplineAsiaSupport.whole(quantity), tracked,
            extension(locked, product.getOutOfStockOrderable()));
    }

    private static Extensions<InventoryExtension> extension(BigDecimal locked, Boolean outOfStockOrderable) {
        return Extensions.of(List.of(new ShoplineAsiaInventory(locked, outOfStockOrderable)));
    }
}
