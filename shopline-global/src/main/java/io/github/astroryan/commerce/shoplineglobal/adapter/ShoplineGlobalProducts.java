package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.ProductOperations;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineglobal.admin.ShoplineGlobalLinkHeader;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.CreateAProductRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.DeleteAProductRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.GetAProductRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.GetProductsRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.UpdateAProductRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAProductBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAProductBodyProduct;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAProductBodyProductMediaItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAProductBodyProductOptionsItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAVariantBodyVariant;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateAProductBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateAProductBodyProduct;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalProduct;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalVariant;
import io.github.astroryan.commerce.extension.Extensions;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Products on Admin REST. A product of SHOPLINE global has no currency on its prices: the first operation of
 * a store that returns a product reads the store's currency before its own request ({@code GET
 * /merchants/shop.json}, once per store while the application runs).
 */
final class ShoplineGlobalProducts implements ProductOperations {

    /** {@code options}: "Maximum size: 5". */
    static final int MOST_OPTIONS = 5;

    /**
     * {@code combined_listing_role} of the product list for "every product". The specification gives the
     * parameter the default {@code child,no_role}, which leaves out the parent product of a combined listing;
     * this is the default with the third value the parameter has.
     */
    static final String EVERY_COMBINED_LISTING_ROLE = "parent,child,no_role";

    private final ShoplineGlobalContext context;

    ShoplineGlobalProducts(ShoplineGlobalContext context) {
        this.context = context;
    }

    @Override
    public Mono<Product> get(String productId) {
        return context.mono(Capability.PRODUCT_GET, () -> context.currency().flatMap(currency ->
            ShoplineGlobalContext.emptyWhenMissing(context.api.product()
                    .getAProduct(GetAProductRequest.builder().productId(productId).build()))
                .filter(response -> response.getProduct() != null)
                .map(response -> ShoplineGlobalProductMapper.product(context, response.getProduct(), currency))));
    }

    /**
     * One page of at most 50 products; the cursor is the {@code page_info} of SHOPLINE's {@code link} header,
     * and a request with a cursor carries no filter, because the cursor holds them. The first page names
     * every role of a combined listing ({@link #EVERY_COMBINED_LISTING_ROLE}).
     */
    @Override
    public Mono<Page<Product>> list(ProductQuery query) {
        return context.mono(Capability.PRODUCT_LIST, () -> {
            context.reportIgnored(query.scope());
            GetProductsRequest request = GetProductsRequest.builder()
                .limit(ShoplineGlobalPagingLimits.limit(query.pageSize(), ShoplineGlobalPagingLimits.PRODUCTS))
                .pageInfo(query.cursor())
                .combinedListingRole(query.cursor() == null ? EVERY_COMBINED_LISTING_ROLE : null)
                .build();
            return context.currency().flatMap(currency -> context.api.product().getProductsWithResponse(request)
                .map(response -> {
                    List<Product> products = new ArrayList<>();
                    if (response.body() != null && response.body().getProducts() != null) {
                        response.body().getProducts().forEach(product ->
                            products.add(ShoplineGlobalProductMapper.product(context, product, currency)));
                    }
                    return new Page<>(products, ShoplineGlobalLinkHeader.nextPageInfo(response));
                }));
        });
    }

    /**
     * One request. The values of an option are the ones its variants use: SHOPLINE takes the option names and
     * derives the values, so a value of {@code options} that no variant has does not exist afterwards. A
     * product without variants gets SHOPLINE's default variant.
     *
     * <p>The request is never sent again after an HTTP 5xx. To find out whether it was processed, list the
     * products with the native client by {@code handle} or {@code title}.
     */
    @Override
    public Mono<Product> create(CreateProduct request) {
        return context.mono(Capability.PRODUCT_CREATE, () -> {
            Optional<ShoplineGlobalProduct> extension = context.select(request.extensions(), ShoplineGlobalProduct.class);
            context.reportIgnored(request.scope());
            if (extension.map(ShoplineGlobalProduct::standardCategoryId).isPresent()) {
                throw context.invalid(Extensions.fieldName(ShoplineGlobalProduct.class, "standardCategoryId"),
                    "SHOPLINE global takes the standard category on update only; set it with products().update");
            }
            List<String> optionNames = optionNames(request);
            List<Optional<ShoplineGlobalVariant>> variantExtensions = new ArrayList<>();
            for (CreateVariant variant : request.variants()) {
                variantExtensions.add(context.select(variant.extensions(), ShoplineGlobalVariant.class));
                context.reportIgnored(variant.scope());
            }
            CreateAProductBodyProduct.Builder product = CreateAProductBodyProduct.builder()
                .title(request.title())
                .bodyHtml(request.descriptionHtml())
                .handle(request.handle())
                .status(status(request.status()))
                .vendor(request.vendor())
                .subtitle(extension.map(ShoplineGlobalProduct::subtitle).orElse(null))
                .spu(extension.map(ShoplineGlobalProduct::spu).orElse(null))
                .productCategory(extension.map(ShoplineGlobalProduct::productCategory).orElse(null));
            if (!request.tags().isEmpty()) {
                product.tags(request.tags());
            }
            if (!optionNames.isEmpty()) {
                product.options(optionNames.stream()
                    .map(name -> CreateAProductBodyProductOptionsItem.builder().name(name).build()).toList());
            }
            if (!request.images().isEmpty()) {
                product.media(request.images().stream().map(ShoplineGlobalProducts::media).toList());
            }
            return context.currency().flatMap(currency -> {
                List<CreateAVariantBodyVariant> variants = new ArrayList<>();
                for (int i = 0; i < request.variants().size(); i++) {
                    CreateVariant variant = request.variants().get(i);
                    variants.add(ShoplineGlobalVariants.body(context, currency, optionNames, variant.sku(), variant.barcode(),
                        variant.price(), variant.compareAtPrice(), variant.optionValues(), variantExtensions.get(i)));
                }
                if (!variants.isEmpty()) {
                    product.variants(variants);
                }
                return context.api.product().createAProduct(CreateAProductRequest.builder()
                        .body(CreateAProductBody.builder().product(product.build()).build()).build())
                    .map(response -> ShoplineGlobalProductMapper.product(context, response.getProduct(), currency));
            });
        });
    }

    /**
     * One request that carries only the fields that are set. Not sent again after an HTTP 5xx; read the
     * product to find out whether it was processed.
     */
    @Override
    public Mono<Product> update(String productId, UpdateProduct request) {
        return context.mono(Capability.PRODUCT_UPDATE, () -> {
            Optional<ShoplineGlobalProduct> extension = context.select(request.extensions(), ShoplineGlobalProduct.class);
            context.reportIgnored(request.scope());
            UpdateAProductBodyProduct product = UpdateAProductBodyProduct.builder()
                .title(request.title())
                .bodyHtml(request.descriptionHtml())
                .handle(request.handle())
                .status(status(request.status()))
                .vendor(request.vendor())
                // An empty list is sent and removes all tags; null is not sent
                .tags(request.tags())
                .subtitle(extension.map(ShoplineGlobalProduct::subtitle).orElse(null))
                .spu(extension.map(ShoplineGlobalProduct::spu).orElse(null))
                .productCategory(extension.map(ShoplineGlobalProduct::productCategory).orElse(null))
                .standardCategoryId(extension.map(ShoplineGlobalProduct::standardCategoryId).orElse(null))
                .build();
            return context.currency().flatMap(currency -> context.api.product().updateAProduct(UpdateAProductRequest.builder()
                    .productId(productId).body(UpdateAProductBody.builder().product(product).build()).build())
                .map(response -> ShoplineGlobalProductMapper.product(context, response.getProduct(), currency)));
        });
    }

    @Override
    public Mono<Void> delete(String productId) {
        return context.mono(Capability.PRODUCT_DELETE, () -> context.api.product()
            .deleteAProduct(DeleteAProductRequest.builder().productId(productId).build()));
    }

    private String status(ProductStatus status) {
        if (status == null) {
            return null;
        }
        String value = ShoplineGlobalStatuses.product(status);
        if (value == null) {
            throw context.invalid("status", status + " is not a status SHOPLINE global can store; it has active, draft and archived");
        }
        return value;
    }

    // The names of "options"; a request without them names its options through the values of its variants
    private List<String> optionNames(CreateProduct request) {
        List<String> names = new ArrayList<>();
        for (ProductOption option : request.options()) {
            names.add(option.name());
        }
        if (names.isEmpty()) {
            for (CreateVariant variant : request.variants()) {
                for (OptionValue value : variant.optionValues()) {
                    if (!names.contains(value.name())) {
                        names.add(value.name());
                    }
                }
            }
        }
        if (names.size() > MOST_OPTIONS) {
            throw context.invalid("options", "SHOPLINE global takes at most " + MOST_OPTIONS + " options, not " + names.size());
        }
        return names;
    }

    private static CreateAProductBodyProductMediaItem media(Image image) {
        return CreateAProductBodyProductMediaItem.builder().contentType("IMAGE").originalSource(image.url())
            .alt(image.altText()).build();
    }
}
