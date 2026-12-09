package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.ProductOperations;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaProduct;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaVariant;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPaging;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPagingLimits;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.CreateProductRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.DeleteProductRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.GetProductRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.GetProductsRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.UpdateProductRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CreateProductBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CreateProductBodyProduct;
import io.github.astroryan.commerce.shoplineasia.openapi.model.GetProductsResponse;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateProductBody;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

/**
 * Products of a SHOPLINE Asia store. Every operation that reads or writes text first needs the
 * store's default language, which costs one request for the first such operation of a store.
 *
 * <p>No write is sent again after a server error or a lost connection. Whether a create was
 * processed shows in the product list, by title or SKU.
 */
final class ShoplineAsiaProductOperations implements ProductOperations {

    private final ShoplineAsiaSupport support;
    private final ShoplineAsiaProductMapper mapper;

    ShoplineAsiaProductOperations(ShoplineAsiaSupport support, ShoplineAsiaProductMapper mapper) {
        this.support = support;
        this.mapper = mapper;
    }

    @Override
    public Mono<Product> get(String productId) {
        return support.call(Capability.PRODUCT_GET, () -> support.facts().flatMap(facts ->
            ShoplineAsiaSupport.emptyWhenMissing(read(productId)).map(product -> mapper.product(product, facts.defaultLanguage()))));
    }

    /** The cursor is the ID of the last product of the page before ({@code previous_id}); the list ends on a short page. */
    @Override
    public Mono<Page<Product>> list(ProductQuery query) {
        return support.call(Capability.PRODUCT_LIST, () -> {
            query.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            int pageSize = query.pageSize() == null ? ShoplineAsiaPagingLimits.DEFAULT_PER_PAGE : query.pageSize();
            return support.facts().flatMap(facts -> ShoplineAsiaPaging.page(query.cursor(), pageSize,
                    (previousId, perPage) -> support.api.products()
                        .getProducts(GetProductsRequest.builder().previousId(previousId).perPage(perPage).build())
                        .map(ShoplineAsiaProductOperations::items),
                    io.github.astroryan.commerce.shoplineasia.openapi.model.Product::getId)
                .map(page -> new Page<>(
                    page.items().stream().map(product -> mapper.product(product, facts.defaultLanguage())).toList(),
                    page.nextCursor())));
        });
    }

    /**
     * Creates a product without variations: the one variant of the request is the product itself
     * (SKU, prices) and gives the price the platform requires. Variations are added afterwards
     * with {@code variants().create}.
     */
    @Override
    public Mono<Product> create(CreateProduct request) {
        return support.call(Capability.PRODUCT_CREATE, () -> {
            // A value of the request the platform cannot take: a validation error with its field, not "unsupported"
            String withVariations = "options and variants with option values cannot be created with the product; create "
                + "the product with one variant and add each variation with variants().create";
            if (!request.options().isEmpty()) {
                throw support.invalid("options", withVariations);
            }
            if (request.variants().size() > 1) {
                throw support.invalid("variants", withVariations);
            }
            if (request.variants().size() == 1 && !request.variants().get(0).optionValues().isEmpty()) {
                throw support.invalid("variants[0].optionValues", withVariations);
            }
            ShoplineAsiaProduct extension = request.extensions()
                .select(Platform.SHOPLINE_ASIA, ShoplineAsiaProduct.class, support.ignored).orElse(null);
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            Map<String, String> titles = extension == null ? null : extension.titleTranslations();
            if ((request.title() == null || request.title().isBlank()) && (titles == null || titles.isEmpty())) {
                throw support.invalid("title", "is required");
            }
            if (request.variants().isEmpty() || request.variants().get(0).price() == null) {
                throw support.invalid("variants", "one variant with a price is required: SHOPLINE Asia creates no product "
                    + "without a price");
            }
            CreateVariant variant = request.variants().get(0);
            ShoplineAsiaVariant variantExtension = variant.extensions()
                .select(Platform.SHOPLINE_ASIA, ShoplineAsiaVariant.class, support.ignored).orElse(null);
            variant.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (variant.barcode() != null) {
                throw support.invalid("variants[0].barcode", "the Open API cannot write a barcode; "
                    + Extensions.fieldName(ShoplineAsiaVariant.class, "gtin") + " is the writable code");
            }
            if (request.handle() != null) {
                throw support.invalid("handle", "SHOPLINE Asia products have no handle");
            }
            if (request.images().stream().map(Image::altText).anyMatch(alt -> alt != null)) {
                throw support.invalid("images", "an image is created from its URL only; the alternative text cannot be set");
            }
            String status = statusToWrite(request.status());
            String tags = request.tags().isEmpty() ? null : tagsToWrite(request.tags());
            checkLanguages(extension);

            return support.facts().flatMap(facts -> {
                ShoplineAsiaProductMapper.Prices prices = mapper.pricesToWrite("variants[0].", variant.price(),
                    variant.compareAtPrice(), variantExtension, facts);
                CreateProductBodyProduct.Builder product = CreateProductBodyProduct.builder()
                    .titleTranslations(support.translatable("title", facts.defaultLanguage(), request.title(), titles))
                    .descriptionTranslations(support.translatable("descriptionHtml", facts.defaultLanguage(),
                        request.descriptionHtml(), extension == null ? null : extension.descriptionTranslations()))
                    .status(status == null ? null
                        : io.github.astroryan.commerce.shoplineasia.openapi.model.ProductStatus.fromValue(status))
                    .brand(request.vendor())
                    .tags(tags)
                    .images(request.images().isEmpty() ? null : request.images().stream().map(Image::url).toList())
                    .sku(variant.sku())
                    .price(prices.price())
                    .priceSale(prices.priceSale());
                if (extension != null) {
                    product.summaryTranslations(support.translatable(
                            Extensions.fieldName(ShoplineAsiaProduct.class, "summaryTranslations"), facts.defaultLanguage(),
                            null, extension.summaryTranslations()))
                        .categoryIds(extension.categoryIds())
                        .samePrice(extension.samePrice())
                        .unlimitedQuantity(extension.unlimitedQuantity());
                }
                if (variantExtension != null) {
                    product.memberPrice(variantExtension.memberPrice()).retailPrice(variantExtension.retailPrice())
                        .cost(variantExtension.cost()).gtin(variantExtension.gtin()).mpn(variantExtension.mpn())
                        .preorderLimit(variantExtension.preorderLimit());
                }
                return support.api.products().createProduct(CreateProductRequest.builder()
                        .body(CreateProductBody.builder().product(product.build()).build()).build())
                    .map(created -> mapper.product(created, facts.defaultLanguage()));
            });
        });
    }

    /**
     * Sends only what is set. Text is sent for the languages that are set, the unified text for the
     * store's default language. An empty tag list is sent as an empty string.
     */
    @Override
    public Mono<Product> update(String productId, UpdateProduct request) {
        return support.call(Capability.PRODUCT_UPDATE, () -> {
            ShoplineAsiaProduct extension = request.extensions()
                .select(Platform.SHOPLINE_ASIA, ShoplineAsiaProduct.class, support.ignored).orElse(null);
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (request.handle() != null) {
                throw support.invalid("handle", "SHOPLINE Asia products have no handle");
            }
            String status = statusToWrite(request.status());
            String tags = request.tags() == null ? null : tagsToWrite(request.tags());
            checkLanguages(extension);

            return support.facts().flatMap(facts -> {
                UpdateProductBody.Builder body = UpdateProductBody.builder()
                    .titleTranslations(support.translatable("title", facts.defaultLanguage(), request.title(),
                        extension == null ? null : extension.titleTranslations()))
                    .descriptionTranslations(support.translatable("descriptionHtml", facts.defaultLanguage(),
                        request.descriptionHtml(), extension == null ? null : extension.descriptionTranslations()))
                    .status(status == null ? null
                        : io.github.astroryan.commerce.shoplineasia.openapi.model.ProductStatus.fromValue(status))
                    .brand(request.vendor())
                    .tags(tags);
                if (extension != null) {
                    body.summaryTranslations(support.translatable(
                            Extensions.fieldName(ShoplineAsiaProduct.class, "summaryTranslations"), facts.defaultLanguage(),
                            null, extension.summaryTranslations()))
                        .categoryIds(extension.categoryIds())
                        .samePrice(extension.samePrice())
                        .unlimitedQuantity(extension.unlimitedQuantity());
                }
                return support.api.products()
                    .updateProduct(UpdateProductRequest.builder().id(productId).body(body.build()).build())
                    .map(updated -> mapper.product(updated, facts.defaultLanguage()));
            });
        });
    }

    @Override
    public Mono<Void> delete(String productId) {
        return support.call(Capability.PRODUCT_DELETE, () -> support.api.products()
            .deleteProduct(DeleteProductRequest.builder().id(productId).build()).then());
    }

    /** The native product, for the variant and inventory operations too: they have no request of their own. */
    Mono<io.github.astroryan.commerce.shoplineasia.openapi.model.Product> read(String productId) {
        return support.api.products().getProduct(GetProductRequest.builder().id(productId).build());
    }

    private static List<io.github.astroryan.commerce.shoplineasia.openapi.model.Product> items(GetProductsResponse response) {
        return response.getItems() == null ? List.of() : response.getItems();
    }

    private String statusToWrite(ProductStatus status) {
        if (status == null) {
            return null;
        }
        String raw = ShoplineAsiaStatuses.productToWrite(status);
        if (raw == null) {
            throw support.invalid("status", status + " cannot be written: a SHOPLINE Asia product is ACTIVE or DRAFT, and "
                + "it is removed by deleting it");
        }
        return raw;
    }

    /** The platform takes the tags of a write as one string, separated by commas. */
    private String tagsToWrite(List<String> tags) {
        if (tags.stream().anyMatch(tag -> tag.contains(","))) {
            throw support.invalid("tags", "a tag must not contain a comma: SHOPLINE Asia takes the tags as one "
                + "comma-separated string");
        }
        return String.join(",", tags);
    }

    private void checkLanguages(ShoplineAsiaProduct extension) {
        if (extension != null) {
            support.checkLanguages(Extensions.fieldName(ShoplineAsiaProduct.class, "titleTranslations"),
                extension.titleTranslations());
            support.checkLanguages(Extensions.fieldName(ShoplineAsiaProduct.class, "descriptionTranslations"),
                extension.descriptionTranslations());
            support.checkLanguages(Extensions.fieldName(ShoplineAsiaProduct.class, "summaryTranslations"),
                extension.summaryTranslations());
        }
    }
}
