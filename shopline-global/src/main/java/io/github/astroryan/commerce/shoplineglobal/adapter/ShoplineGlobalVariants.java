package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.VariantOperations;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.GetAProductRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductVariantApi.CreateAVariantRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductVariantApi.DeleteAVariantRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductVariantApi.UpdateAVariantRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAVariantBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAVariantBodyVariant;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetProductsResponseProductsItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetProductsResponseProductsItemVariantsItem;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalVariant;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Optional;

/**
 * Variants on Admin REST. A variant of SHOPLINE global has the values of its options ({@code option1} to
 * {@code option5}) and not their names, which the product has. So the variants are read from the product
 * ({@code GET /products/{product_id}.json}, one request with the names and all variants), and creating or
 * updating one reads the product first: two requests, of which only the second one writes.
 */
final class ShoplineGlobalVariants implements VariantOperations {

    private final ShoplineGlobalContext context;

    ShoplineGlobalVariants(ShoplineGlobalContext context) {
        this.context = context;
    }

    /** One request. A product that does not exist fails with {@code NOT_FOUND}. */
    @Override
    public Flux<Variant> list(String productId) {
        return context.flux(Capability.VARIANT_LIST, () -> context.currency().flatMapMany(currency ->
            product(productId).flatMapIterable(product -> variants(product).stream()
                .map(variant -> ShoplineGlobalProductMapper.variant(context, variant, productId,
                    ShoplineGlobalProductMapper.optionNames(product), currency))
                .toList())));
    }

    /** One request. Empty when the product does not exist or has no such variant. */
    @Override
    public Mono<Variant> get(String productId, String variantId) {
        return context.mono(Capability.VARIANT_GET, () -> context.currency().flatMap(currency ->
            ShoplineGlobalContext.emptyWhenMissing(product(productId)).flatMap(product -> Mono.justOrEmpty(
                variants(product).stream().filter(variant -> variantId.equals(variant.getId())).findFirst()
                    .map(variant -> ShoplineGlobalProductMapper.variant(context, variant, productId,
                        ShoplineGlobalProductMapper.optionNames(product), currency))))));
    }

    /**
     * Two requests: the product, for the names of its options, then the new variant. Each option value of the
     * request must name an option of the product. The write is never sent again after an HTTP 5xx; list the
     * variants to find out whether it was processed.
     */
    @Override
    public Mono<Variant> create(String productId, CreateVariant request) {
        return context.mono(Capability.VARIANT_CREATE, () -> {
            Optional<ShoplineGlobalVariant> extension = context.select(request.extensions(), ShoplineGlobalVariant.class);
            context.reportIgnored(request.scope());
            return context.currency().flatMap(currency -> product(productId).flatMap(product -> {
                List<String> optionNames = ShoplineGlobalProductMapper.optionNames(product);
                CreateAVariantBodyVariant body = body(context, currency, optionNames, request.sku(), request.barcode(),
                    request.price(), request.compareAtPrice(), request.optionValues(), extension);
                return context.api.productVariant().createAVariant(CreateAVariantRequest.builder().productId(productId)
                        .body(CreateAVariantBody.builder().variant(body).build()).build())
                    .map(response -> ShoplineGlobalProductMapper.variant(context, response.getVariant(), productId,
                        optionNames, currency));
            }));
        });
    }

    /**
     * Two requests: the product, for the names of its options and to see that the variant is one of its
     * variants, then the change, which carries only the fields that are set. Not sent again after an HTTP 5xx.
     */
    @Override
    public Mono<Variant> update(String productId, String variantId, UpdateVariant request) {
        return context.mono(Capability.VARIANT_UPDATE, () -> {
            Optional<ShoplineGlobalVariant> extension = context.select(request.extensions(), ShoplineGlobalVariant.class);
            context.reportIgnored(request.scope());
            return context.currency().flatMap(currency -> product(productId).flatMap(product -> {
                if (variants(product).stream().noneMatch(variant -> variantId.equals(variant.getId()))) {
                    return Mono.error(context.notFound("Variant " + variantId + " of product " + productId));
                }
                List<String> optionNames = ShoplineGlobalProductMapper.optionNames(product);
                CreateAVariantBodyVariant body = body(context, currency, optionNames, request.sku(), request.barcode(),
                    request.price(), request.compareAtPrice(), request.optionValues(), extension);
                return context.api.productVariant().updateAVariant(UpdateAVariantRequest.builder().variantId(variantId)
                        .body(CreateAVariantBody.builder().variant(body).build()).build())
                    .map(response -> ShoplineGlobalProductMapper.variant(context, response.getVariant(), productId,
                        optionNames, currency));
            }));
        });
    }

    @Override
    public Mono<Void> delete(String productId, String variantId) {
        return context.mono(Capability.VARIANT_DELETE, () -> context.api.productVariant()
            .deleteAVariant(DeleteAVariantRequest.builder().productId(productId).variantId(variantId).build()));
    }

    private Mono<GetProductsResponseProductsItem> product(String productId) {
        return context.api.product().getAProduct(GetAProductRequest.builder().productId(productId).build())
            .flatMap(response -> response.getProduct() == null
                ? Mono.error(context.notFound("Product " + productId))
                : Mono.just(context.mapper.convertValue(response.getProduct(), GetProductsResponseProductsItem.class)));
    }

    private static List<GetProductsResponseProductsItemVariantsItem> variants(GetProductsResponseProductsItem product) {
        return product.getVariants() == null ? List.of() : product.getVariants();
    }

    /**
     * The body of a new or changed variant, also inside a new product; a value that is null is not sent.
     *
     * @param optionNames  the names of the product's options, in the order of {@code option1} to {@code option5}
     * @param optionValues null for none
     */
    static CreateAVariantBodyVariant body(ShoplineGlobalContext context, String currency, List<String> optionNames,
                                          String sku, String barcode, Money price, Money compareAtPrice,
                                          List<OptionValue> optionValues, Optional<ShoplineGlobalVariant> extension) {
        context.requireStoreCurrency("price", price, currency);
        context.requireStoreCurrency("compareAtPrice", compareAtPrice, currency);
        CreateAVariantBodyVariant.Builder variant = CreateAVariantBodyVariant.builder()
            .sku(sku)
            .barcode(barcode)
            .price(ShoplineGlobalValues.amount(price))
            .compareAtPrice(ShoplineGlobalValues.amount(compareAtPrice))
            .inventoryTracker(extension.map(ShoplineGlobalVariant::inventoryTracker).orElse(null))
            .inventoryPolicy(extension.map(ShoplineGlobalVariant::inventoryPolicy).orElse(null));
        for (OptionValue value : optionValues == null ? List.<OptionValue>of() : optionValues) {
            switch (optionNames.indexOf(value.name())) {
                case 0 -> variant.option1(value.value());
                case 1 -> variant.option2(value.value());
                case 2 -> variant.option3(value.value());
                case 3 -> variant.option4(value.value());
                case 4 -> variant.option5(value.value());
                default -> throw context.invalid("optionValues", "the product has no option named " + value.name()
                    + "; its options are " + optionNames);
            }
        }
        return variant.build();
    }
}
