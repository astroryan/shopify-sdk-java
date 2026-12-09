package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.ProductOperations;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FileContentType;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FileSetInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryItemInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.OptionSetInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.OptionValueSetInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductDeleteInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductSetInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductUpdateInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductVariantSetInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.SEOInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.VariantOptionValueInput;
import io.github.astroryan.commerce.shopify.ext.ShopifyProduct;
import io.github.astroryan.commerce.shopify.ext.ShopifyVariant;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Products, each operation one request; the first {@code create} of a store with a price is preceded by
 * one read of the shop's currency, because Shopify takes a price without a currency and a price in
 * another one is refused here.
 *
 * <p>{@code create} is the mutation {@code productSet}, which writes the product with its options,
 * variants and images in one step; nothing is left behind when Shopify refuses it. No write here
 * carries an idempotency key, so none is sent again after an HTTP 5xx: a caller that gets a failure
 * of kind {@code SERVER} or {@code TRANSPORT} from {@code create} looks for the product by its handle
 * before creating it again.
 */
final class ShopifyProductOperations implements ProductOperations {

    /** What Shopify calls the one option and value of a product without options. */
    static final String DEFAULT_OPTION = "Title";
    static final String DEFAULT_OPTION_VALUE = "Default Title";

    /**
     * The search of a product list: every status the stored schema lists for the {@code status} term. The
     * schema gives that term the default {@code active}, so a list without it would leave out the draft, the
     * archived and the unlisted products. To confirm with a store: when the default turns out not to apply,
     * a list without a search reads the same products without going through Shopify's search.
     */
    static final String EVERY_STATUS = "status:active,archived,draft,unlisted";

    private final ShopifyCommerceClient client;

    ShopifyProductOperations(ShopifyCommerceClient client) {
        this.client = client;
    }

    @Override
    public Mono<Product> get(String productId) {
        return client.call(Capability.PRODUCT_GET, () -> client.execute(AdminQueries.product(productId)
                .select(product -> ShopifyMapping.product(product, ShopifyPageLimits.GET_VARIANTS, ShopifyPageLimits.GET_IMAGES)))
            .map(product -> ShopifyMapping.product(client.store(), product)));
    }

    @Override
    public Mono<Page<Product>> list(ProductQuery query) {
        return client.call(Capability.PRODUCT_LIST, () -> {
            client.ignoreForeign(query.scope());
            AdminQueries.ProductsQuery products = AdminQueries.products()
                .first(ShopifyPageLimits.pageSize(query.pageSize(), ShopifyPageLimits.PRODUCTS))
                .query(EVERY_STATUS)
                .select(product -> ShopifyMapping.product(product, ShopifyPageLimits.LIST_VARIANTS, ShopifyPageLimits.LIST_IMAGES));
            if (query.cursor() != null) {
                products.after(query.cursor());
            }
            return client.page(products, product -> ShopifyMapping.product(client.store(), product));
        });
    }

    @Override
    public Mono<Product> create(CreateProduct request) {
        return client.call(Capability.PRODUCT_CREATE, () -> {
            Optional<ShopifyProduct> extension = request.extensions().select(Platform.SHOPIFY, ShopifyProduct.class, client.ignored);
            client.ignoreForeign(request.scope());
            if (request.title() == null || request.title().isBlank()) {
                throw client.invalid("title", "is required");
            }
            if (request.status() == ProductStatus.UNKNOWN) {
                throw client.invalid("status", "must be ACTIVE, DRAFT or ARCHIVED");
            }
            ProductSetInput.Builder input = ProductSetInput.builder().title(request.title())
                .descriptionHtml(request.descriptionHtml()).handle(request.handle())
                .status(ShopifyMapping.productStatus(request.status())).vendor(request.vendor())
                .tags(request.tags().isEmpty() ? null : request.tags());
            extension.ifPresent(shopify -> input.productType(shopify.productType()).templateSuffix(shopify.templateSuffix())
                .category(shopify.category()).seo(seo(shopify)));
            if (!request.images().isEmpty()) {
                input.files(request.images().stream().map(image -> FileSetInput.builder().originalSource(image.url())
                    .alt(image.altText()).contentType(FileContentType.IMAGE).build()).toList());
            }
            options(request, input);
            Map<String, Money> prices = new LinkedHashMap<>();
            for (int i = 0; i < request.variants().size(); i++) {
                prices.put("variants[" + i + "].price", request.variants().get(i).price());
                prices.put("variants[" + i + "].compareAtPrice", request.variants().get(i).compareAtPrice());
            }

            return client.sameCurrency(prices).then(Mono.defer(() -> client.execute(AdminMutations.productSet(input.build())
                .select(payload -> payload.product(
                    product -> ShopifyMapping.product(product, ShopifyPageLimits.GET_VARIANTS, ShopifyPageLimits.GET_IMAGES))))))
                .flatMap(payload -> payload.product() != null
                    ? Mono.just(ShopifyMapping.product(client.store(), payload.product()))
                    : Mono.error(CommerceException.builder(ErrorKind.SERVER, "productSet returned neither a product nor an error")
                        .store(client.store()).build()));
        });
    }

    // Options and variants go together: every variant names one value of every option
    private void options(CreateProduct request, ProductSetInput.Builder input) {
        List<ProductOption> options = request.options();
        List<CreateVariant> variants = request.variants();
        if (variants.isEmpty()) {
            if (!options.isEmpty()) {
                throw client.invalid("options", "need variants: Shopify creates a product with options from its variants");
            }
            return;
        }
        boolean defaultOption = options.isEmpty();
        if (defaultOption && variants.size() > 1) {
            throw client.invalid("options", "are required when the product has several variants");
        }
        List<ProductVariantSetInput> variantInputs = new ArrayList<>();
        for (int i = 0; i < variants.size(); i++) {
            CreateVariant variant = variants.get(i);
            Optional<ShopifyVariant> shopify = variant.extensions().select(Platform.SHOPIFY, ShopifyVariant.class, client.ignored);
            client.ignoreForeign(variant.scope());
            List<OptionValue> values = variant.optionValues();
            if (defaultOption && !values.isEmpty()) {
                throw client.invalid("variants[" + i + "].optionValues", "name options that the product does not have");
            }
            if (!defaultOption && values.size() != options.size()) {
                throw client.invalid("variants[" + i + "].optionValues", "must name one value for each of the product's options");
            }
            variantInputs.add(ProductVariantSetInput.builder()
                .optionValues(defaultOption ? List.of(optionValue(DEFAULT_OPTION, DEFAULT_OPTION_VALUE))
                    : values.stream().map(value -> optionValue(value.name(), value.value())).toList())
                .sku(variant.sku()).barcode(variant.barcode())
                .price(variant.price() != null ? variant.price().amount() : null)
                .compareAtPrice(variant.compareAtPrice() != null ? variant.compareAtPrice().amount() : null)
                .inventoryItem(shopify.map(ShopifyVariant::tracked)
                    .map(tracked -> InventoryItemInput.builder().tracked(tracked).build()).orElse(null))
                .build());
        }
        input.variants(variantInputs);
        input.productOptions(defaultOption
            ? List.of(option(new ProductOption(DEFAULT_OPTION, List.of(DEFAULT_OPTION_VALUE))))
            : options.stream().map(ShopifyProductOperations::option).toList());
    }

    private static OptionSetInput option(ProductOption option) {
        return OptionSetInput.builder().name(option.name())
            .values(option.values().stream().map(value -> OptionValueSetInput.builder().name(value).build()).toList()).build();
    }

    static VariantOptionValueInput optionValue(String option, String value) {
        return VariantOptionValueInput.builder().optionName(option).name(value).build();
    }

    private static SEOInput seo(ShopifyProduct extension) {
        return extension.seoTitle() == null && extension.seoDescription() == null ? null
            : SEOInput.builder().title(extension.seoTitle()).description(extension.seoDescription()).build();
    }

    @Override
    public Mono<Product> update(String productId, UpdateProduct request) {
        return client.call(Capability.PRODUCT_UPDATE, () -> {
            Optional<ShopifyProduct> extension = request.extensions().select(Platform.SHOPIFY, ShopifyProduct.class, client.ignored);
            client.ignoreForeign(request.scope());
            if (request.status() == ProductStatus.UNKNOWN) {
                throw client.invalid("status", "must be ACTIVE, DRAFT or ARCHIVED");
            }
            // A field that is null is not written, so Shopify leaves it as it is
            ProductUpdateInput.Builder input = ProductUpdateInput.builder().id(productId).title(request.title())
                .descriptionHtml(request.descriptionHtml()).handle(request.handle())
                .status(ShopifyMapping.productStatus(request.status())).vendor(request.vendor()).tags(request.tags());
            extension.ifPresent(shopify -> input.productType(shopify.productType()).templateSuffix(shopify.templateSuffix())
                .category(shopify.category()).seo(seo(shopify)));

            return client.execute(AdminMutations.productUpdate().product(input.build()).select(payload -> payload.product(
                    product -> ShopifyMapping.product(product, ShopifyPageLimits.GET_VARIANTS, ShopifyPageLimits.GET_IMAGES))))
                .flatMap(payload -> Mono.justOrEmpty(payload.product()))
                .map(product -> ShopifyMapping.product(client.store(), product))
                .as(updated -> client.required(updated, "product " + productId));
        });
    }

    @Override
    public Mono<Void> delete(String productId) {
        return client.call(Capability.PRODUCT_DELETE, () -> client.execute(
                AdminMutations.productDelete(ProductDeleteInput.builder().id(productId).build())
                    .select(payload -> payload.deletedProductId()))
            .then());
    }
}
