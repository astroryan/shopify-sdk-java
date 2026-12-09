package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.VariantOperations;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.VariantExtension;
import io.github.astroryan.commerce.graphql.Connection;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryItemInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductVariant;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductVariantsBulkInput;
import io.github.astroryan.commerce.shopify.ext.ShopifyVariant;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Variants, each operation one request; {@code list} sends one request per
 * {@value ShopifyPageLimits#VARIANTS} variants, and the first write of a price in a store is preceded by
 * one read of the shop's currency. The writes are the bulk mutations of Shopify with one
 * variant; they carry no idempotency key and are not sent again after an HTTP 5xx: after such a
 * failure {@code list} shows whether the variant was written.
 */
final class ShopifyVariantOperations implements VariantOperations {

    private final ShopifyCommerceClient client;

    ShopifyVariantOperations(ShopifyCommerceClient client) {
        this.client = client;
    }

    @Override
    public Flux<Variant> list(String productId) {
        return client.callMany(Capability.VARIANT_LIST, () -> variants(productId, null)
            .expand(page -> page.variants().nextCursor() == null ? Mono.empty() : variants(productId, page.variants().nextCursor()))
            .concatMapIterable(page -> page.variants().nodes().stream()
                .map(variant -> ShopifyMapping.variant(client.store(), productId, page.currency(), variant)).toList(), 1));
    }

    private record VariantPage(String currency, Connection<ProductVariant> variants) {
    }

    private Mono<VariantPage> variants(String productId, String after) {
        return client.required(client.execute(AdminQueries.product(productId).select(product -> {
            product.id().priceRangeV2(ShopifyMapping::currency);
            if (after == null) {
                product.variants(ShopifyPageLimits.VARIANTS, ShopifyMapping::variant);
            } else {
                product.variants(ShopifyPageLimits.VARIANTS, arguments -> arguments.after(after), ShopifyMapping::variant);
            }
        })), "product " + productId).map(product -> new VariantPage(ShopifyMapping.currency(product), product.variants()));
    }

    @Override
    public Mono<Variant> get(String productId, String variantId) {
        return client.call(Capability.VARIANT_GET, () -> client.execute(
                AdminQueries.productVariant(variantId).select(ShopifyMapping::variantWithProduct))
            .map(variant -> ShopifyMapping.variant(client.store(), variant))
            // a variant of another product is not this product's variant
            .filter(variant -> productId.equals(variant.productId())));
    }

    @Override
    public Mono<Variant> create(String productId, CreateVariant request) {
        return client.call(Capability.VARIANT_CREATE, () -> {
            ProductVariantsBulkInput input = input(null, request.sku(), request.barcode(), request.price(),
                request.compareAtPrice(), request.optionValues().isEmpty() ? null : request.optionValues(), request.extensions());
            client.ignoreForeign(request.scope());
            return client.sameCurrency(prices(request.price(), request.compareAtPrice()))
                .then(Mono.defer(() -> client.execute(AdminMutations.productVariantsBulkCreate(List.of(input), productId)
                    .select(payload -> payload.productVariants(ShopifyMapping::variantWithProduct)))))
                .flatMap(payload -> first(payload.productVariants()))
                .as(created -> client.required(created, "product " + productId));
        });
    }

    @Override
    public Mono<Variant> update(String productId, String variantId, UpdateVariant request) {
        return client.call(Capability.VARIANT_UPDATE, () -> {
            // A field that is null is not written, so Shopify leaves it as it is
            ProductVariantsBulkInput input = input(variantId, request.sku(), request.barcode(), request.price(),
                request.compareAtPrice(), request.optionValues(), request.extensions());
            client.ignoreForeign(request.scope());
            return client.sameCurrency(prices(request.price(), request.compareAtPrice()))
                .then(Mono.defer(() -> client.execute(AdminMutations.productVariantsBulkUpdate(List.of(input), productId)
                    .select(payload -> payload.productVariants(ShopifyMapping::variantWithProduct)))))
                .flatMap(payload -> first(payload.productVariants()))
                .as(updated -> client.required(updated, "variant " + variantId + " of product " + productId));
        });
    }

    @Override
    public Mono<Void> delete(String productId, String variantId) {
        return client.call(Capability.VARIANT_DELETE, () -> client.execute(
                AdminMutations.productVariantsBulkDelete(List.of(variantId), productId)
                    .select(payload -> payload.product(product -> product.id())))
            .then());
    }

    private Mono<Variant> first(List<ProductVariant> variants) {
        return variants == null || variants.isEmpty() ? Mono.empty()
            : Mono.just(ShopifyMapping.variant(client.store(), variants.get(0)));
    }

    private static Map<String, Money> prices(Money price, Money compareAtPrice) {
        Map<String, Money> prices = new LinkedHashMap<>();
        prices.put("price", price);
        prices.put("compareAtPrice", compareAtPrice);
        return prices;
    }

    // The SKU is a field of the variant's inventory item; the price's currency is the shop's, checked before, and is not sent
    private ProductVariantsBulkInput input(String id, String sku, String barcode, Money price, Money compareAtPrice,
                                           List<OptionValue> optionValues, Extensions<VariantExtension> extensions) {
        Optional<ShopifyVariant> shopify = extensions.select(Platform.SHOPIFY, ShopifyVariant.class, client.ignored);
        Boolean tracked = shopify.map(ShopifyVariant::tracked).orElse(null);
        return ProductVariantsBulkInput.builder().id(id).barcode(barcode)
            .price(price != null ? price.amount() : null)
            .compareAtPrice(compareAtPrice != null ? compareAtPrice.amount() : null)
            .optionValues(optionValues == null ? null : optionValues.stream()
                .map(value -> ShopifyProductOperations.optionValue(value.name(), value.value())).toList())
            .inventoryItem(sku == null && tracked == null ? null
                : InventoryItemInput.builder().sku(sku).tracked(tracked).build())
            .build();
    }
}
