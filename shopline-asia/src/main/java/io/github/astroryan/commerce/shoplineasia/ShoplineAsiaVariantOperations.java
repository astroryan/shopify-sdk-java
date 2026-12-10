package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.VariantOperations;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaVariant;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.CreateProductVariationRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.DeleteProductVariationRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.UpdateProductPriceRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.UpdateProductRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.UpdateProductVariationRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CreateProductVariationBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CreateProductVariationBodyVariantOptionsItem;
import io.github.astroryan.commerce.shoplineasia.openapi.model.GiftVariantOptionsItemType;
import io.github.astroryan.commerce.shoplineasia.openapi.model.ProductVariation;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateProductBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateProductPriceBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateProductVariationBody;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Variants of a SHOPLINE Asia product: its variations, or the product itself when it has none.
 * The platform has no request for one variation or for the variations of a product, so reading
 * reads the product.
 *
 * <p><b>The variant of a product without variations has the product's ID.</b> Updating it writes
 * the product's own SKU and prices; it cannot be deleted. The adapter recognises it by the ID
 * alone and does not read the product first: passing the product's ID as the variant ID of a
 * product that has variations changes the product's own values, which with {@code same_price}
 * are the prices of all its variations.
 *
 * <p>No write is sent again after a server error or a lost connection; reading the variants shows
 * whether it was processed.
 */
final class ShoplineAsiaVariantOperations implements VariantOperations {

    private static final int MOST_OPTIONS = 3;

    private final ShoplineAsiaSupport support;
    private final ShoplineAsiaProductMapper mapper;
    private final ShoplineAsiaProductOperations products;

    ShoplineAsiaVariantOperations(ShoplineAsiaSupport support, ShoplineAsiaProductMapper mapper,
                                  ShoplineAsiaProductOperations products) {
        this.support = support;
        this.mapper = mapper;
        this.products = products;
    }

    @Override
    public Flux<Variant> list(String productId) {
        return support.callMany(Capability.VARIANT_LIST, () -> support.facts().flatMapMany(facts ->
            products.read(productId).flatMapIterable(product -> mapper.variants(product, facts.defaultLanguage()))));
    }

    @Override
    public Mono<Variant> get(String productId, String variantId) {
        return support.call(Capability.VARIANT_GET, () -> support.facts().flatMap(facts ->
            ShoplineAsiaSupport.emptyWhenMissing(products.read(productId))
                .flatMap(product -> Mono.justOrEmpty(find(mapper.variants(product, facts.defaultLanguage()), variantId)))));
    }

    /**
     * Adds a variation. Each option value becomes a variant option of the platform, whose type is
     * {@code color} or {@code size} for an option of that name and {@code custom_1} to
     * {@code custom_3}, in the order of the request, for any other name. The value is written in
     * the store's default language. The answer is the whole product; the new variation is the one
     * whose options are those of the request, type by type, and which has the request's SKU when
     * there is one. When the answer does not show for certain which variation that is, the call
     * fails with kind {@code PARTIAL_WRITE} and {@code resourceId()} = the product: the variation
     * was created, and it is not reported as another one.
     */
    @Override
    public Mono<Variant> create(String productId, CreateVariant request) {
        return support.call(Capability.VARIANT_CREATE, () -> {
            ShoplineAsiaVariant extension = request.extensions()
                .select(Platform.SHOPLINE_ASIA, ShoplineAsiaVariant.class, support.ignored).orElse(null);
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (request.optionValues().isEmpty() || request.optionValues().size() > MOST_OPTIONS) {
                throw support.invalid("optionValues", "a variation needs one to three option values");
            }
            if (request.price() == null) {
                throw support.invalid("price", "is required: SHOPLINE Asia creates no variation without a price");
            }
            refuseUnwritable(request.barcode(), extension);
            List<String> types = optionTypes(request.optionValues());

            return support.facts().flatMap(facts -> {
                ShoplineAsiaProductMapper.Prices prices = mapper.pricesToWrite("", request.price(),
                    request.compareAtPrice(), extension, facts);
                List<CreateProductVariationBodyVariantOptionsItem> options = new ArrayList<>();
                for (int i = 0; i < types.size(); i++) {
                    options.add(CreateProductVariationBodyVariantOptionsItem.builder()
                        .type(GiftVariantOptionsItemType.fromValue(types.get(i)))
                        .nameTranslations(support.translatable("optionValues[" + i + "].value", facts.defaultLanguage(),
                            request.optionValues().get(i).value(), null))
                        .build());
                }
                CreateProductVariationBody.Builder body = CreateProductVariationBody.builder().sku(request.sku())
                    .price(prices.price()).priceSale(prices.priceSale()).variantOptions(options);
                if (extension != null) {
                    body.memberPrice(extension.memberPrice()).retailPrice(extension.retailPrice()).cost(extension.cost())
                        .gtin(extension.gtin()).preorderLimit(extension.preorderLimit());
                }
                return support.api.products()
                    .createProductVariation(CreateProductVariationRequest.builder().productId(productId).body(body.build()).build())
                    .map(product -> created(productId, request, types, product, facts.defaultLanguage()));
            });
        });
    }

    /**
     * The variation a create made, among the variations of the product the platform answered with.
     *
     * <p>It is identified by what was sent, in the platform's own terms: the one variation whose
     * options are, dimension by dimension, those of the request: for each variant option type that
     * was sent ({@code color}, {@code size}, {@code custom_1} ..) the value that was sent in the
     * store's default language, and no other option. The display values alone do not identify it:
     * another variation can have the same values on the other dimensions ("Red / Blue" and
     * "Blue / Red").
     *
     * <p>When the request has a SKU, it is a second, independent identifier, and the two must
     * agree: the variation the options name must carry that SKU. The SKU never identifies a
     * variation by itself.
     *
     * <p>In every other case (no variation or several with those options, an answer whose options
     * cannot be read, a variation with the options and another SKU) the variation exists and cannot
     * be told from the others for certain: the call fails with kind {@code PARTIAL_WRITE} and the
     * product's ID, and never reports another variation as the new one.
     */
    private Variant created(String productId, CreateVariant request, List<String> types,
                            io.github.astroryan.commerce.shoplineasia.openapi.model.Product product, String language) {
        Map<String, String> sent = new LinkedHashMap<>();
        for (int i = 0; i < types.size(); i++) {
            sent.put(types.get(i), request.optionValues().get(i).value());
        }
        List<ProductVariation> variations = product.getVariations() == null ? List.of() : product.getVariations();
        List<ProductVariation> sameOptions = variations.stream()
            .filter(variation -> sent.equals(mapper.optionsByType(product, variation, language))).toList();
        String problem;
        if (sameOptions.size() != 1) {
            problem = (sameOptions.isEmpty() ? "none" : sameOptions.size()) + " of the product's " + variations.size()
                + " variations has the options " + sent + " (the platform may return other values than were sent)";
        } else if (request.sku() != null && !request.sku().equals(sameOptions.get(0).getSku())) {
            problem = "the variation with the options " + sent + " (" + sameOptions.get(0).getId() + ") has the SKU "
                + sameOptions.get(0).getSku() + ", not the SKU " + request.sku() + " that was sent, so it may be another one";
        } else {
            Variant created = find(mapper.variants(product, language), sameOptions.get(0).getId());
            if (created != null) {
                return created;
            }
            problem = "the answer has no variation with the ID " + sameOptions.get(0).getId();
        }
        throw CommerceException.builder(ErrorKind.PARTIAL_WRITE, "The variation was created on product " + productId
                + ", but it cannot be told from the others for certain: " + problem + ". Its ID is unknown. Read the "
                + "product's variants before anything else: creating it again would add a second variation")
            .store(support.store).resourceId(productId).build();
    }

    /**
     * A variation: one write, then the product is read to return the variant with its option
     * values, which the answer to the write does not have (two requests; when the read fails the
     * change is made all the same). A product without variations: the SKU and the codes are
     * written with Update Product and the prices with Update Product Price, so a request that
     * changes both kinds is refused before anything is sent; send two updates.
     */
    @Override
    public Mono<Variant> update(String productId, String variantId, UpdateVariant request) {
        return support.call(Capability.VARIANT_UPDATE, () -> {
            ShoplineAsiaVariant extension = request.extensions()
                .select(Platform.SHOPLINE_ASIA, ShoplineAsiaVariant.class, support.ignored).orElse(null);
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (request.optionValues() != null) {
                throw support.invalid("optionValues", "the option values of a variation cannot be changed; delete it and "
                    + "create another");
            }
            boolean isProduct = variantId != null && variantId.equals(productId);
            refuseUnwritable(request.barcode(), isProduct ? null : extension);
            boolean changesPrices = request.price() != null || request.compareAtPrice() != null || (extension != null
                && (extension.priceSale() != null || extension.memberPrice() != null || extension.retailPrice() != null
                || extension.cost() != null));
            boolean changesOther = request.sku() != null || (extension != null
                && (extension.gtin() != null || extension.mpn() != null || extension.preorderLimit() != null));
            if (isProduct && changesPrices && changesOther) {
                throw support.invalid("price", "a product without variations takes its prices and its SKU, GTIN, MPN and "
                    + "preorder limit in two different requests; send two updates");
            }

            return support.facts().flatMap(facts -> {
                ShoplineAsiaProductMapper.Prices prices = mapper.pricesToWrite("", request.price(),
                    request.compareAtPrice(), extension, facts);
                if (!isProduct) {
                    UpdateProductVariationBody.Builder body = UpdateProductVariationBody.builder().sku(request.sku())
                        .price(prices.price()).priceSale(prices.priceSale());
                    if (extension != null) {
                        body.memberPrice(extension.memberPrice()).retailPrice(extension.retailPrice())
                            .cost(extension.cost()).gtin(extension.gtin()).preorderLimit(extension.preorderLimit());
                    }
                    return support.api.products()
                        .updateProductVariation(UpdateProductVariationRequest.builder().productId(productId).id(variantId)
                            .body(body.build()).build())
                        .then(products.read(productId))
                        .flatMap(product -> Mono.justOrEmpty(find(mapper.variants(product, facts.defaultLanguage()), variantId)))
                        .switchIfEmpty(Mono.error(() -> support.notFound("variation " + variantId + " of product " + productId)));
                }
                if (changesPrices) {
                    UpdateProductPriceBody.Builder body = UpdateProductPriceBody.builder().price(prices.price())
                        .priceSale(prices.priceSale()).memberPrice(extension == null ? null : extension.memberPrice())
                        .retailPrice(extension == null ? null : extension.retailPrice())
                        .cost(extension == null ? null : extension.cost());
                    return support.api.products()
                        .updateProductPrice(UpdateProductPriceRequest.builder().productId(productId).body(body.build()).build())
                        .map(product -> mapper.variants(product, facts.defaultLanguage()).get(0));
                }
                UpdateProductBody.Builder body = UpdateProductBody.builder().sku(request.sku());
                if (extension != null) {
                    body.gtin(extension.gtin()).mpn(extension.mpn()).preorderLimit(extension.preorderLimit());
                }
                return support.api.products()
                    .updateProduct(UpdateProductRequest.builder().id(productId).body(body.build()).build())
                    .map(product -> mapper.variants(product, facts.defaultLanguage()).get(0));
            });
        });
    }

    @Override
    public Mono<Void> delete(String productId, String variantId) {
        return support.call(Capability.VARIANT_DELETE, () -> {
            if (variantId != null && variantId.equals(productId)) {
                throw support.invalid("variantId", "this is the product itself, which has no variations; delete the product");
            }
            return support.api.products()
                .deleteProductVariation(DeleteProductVariationRequest.builder().productId(productId).id(variantId).build())
                .then();
        });
    }

    /** Null when the product has no such variant. */
    static Variant find(List<Variant> variants, String variantId) {
        return variants.stream().filter(variant -> variant.id().equals(variantId)).findFirst().orElse(null);
    }

    private void refuseUnwritable(String barcode, ShoplineAsiaVariant extension) {
        if (barcode != null) {
            throw support.invalid("barcode", "the Open API cannot write a barcode; "
                + Extensions.fieldName(ShoplineAsiaVariant.class, "gtin") + " is the writable code");
        }
        if (extension != null && extension.mpn() != null) {
            throw support.invalid(Extensions.fieldName(ShoplineAsiaVariant.class, "mpn"),
                "can be written on a product without variations only");
        }
    }

    private static List<String> optionTypes(List<OptionValue> values) {
        List<String> types = new ArrayList<>();
        int custom = 0;
        for (OptionValue value : values) {
            String name = value.name() == null ? "" : value.name().toLowerCase(Locale.ROOT);
            types.add(name.equals("color") || name.equals("size") ? name : "custom_" + ++custom);
        }
        return types;
    }
}
