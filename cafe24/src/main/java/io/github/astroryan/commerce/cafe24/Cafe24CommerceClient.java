package io.github.astroryan.commerce.cafe24;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capabilities;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.api.CustomerOperations;
import io.github.astroryan.commerce.api.FulfillmentOperations;
import io.github.astroryan.commerce.api.InventoryOperations;
import io.github.astroryan.commerce.api.OrderOperations;
import io.github.astroryan.commerce.api.ProductOperations;
import io.github.astroryan.commerce.api.StoreOperations;
import io.github.astroryan.commerce.api.VariantOperations;
import io.github.astroryan.commerce.api.WebhookSubscriptionOperations;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.Cafe24AdminApi;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.CustomerCustomersApi.DeleteCustomersByMemberIdRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.GetOrdersByOrderIdRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.GetOrdersByOrderIdShipmentsRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.GetOrdersCountRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.GetOrdersRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.PostOrdersByOrderIdCancellationRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.PostOrdersByOrderIdShipmentsRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.PutOrdersByOrderIdShipmentsByShippingCodeRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.PrivacyCustomersprivacyApi.GetCustomersprivacyByMemberIdRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.PrivacyCustomersprivacyApi.GetCustomersprivacyRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.DeleteProductsByProductNoRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.DeleteProductsByProductNoVariantsByVariantCodeRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.GetProductsByProductNoRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.GetProductsByProductNoVariantsByVariantCodeInventoriesRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.GetProductsRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.PostProductsRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.PutProductsByProductNoRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.PutProductsByProductNoVariantsByVariantCodeInventoriesRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.PutProductsByProductNoVariantsByVariantCodeRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PostOrdersByOrderIdCancellationBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PostOrdersByOrderIdShipmentsBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PostProductsBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PutOrdersByOrderIdShipmentsByShippingCodeBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PutProductsByProductNoBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PutProductsByProductNoVariantsByVariantCodeBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PutProductsByProductNoVariantsByVariantCodeInventoriesBody;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Fulfillment;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Inventory;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Product;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Shop;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Variant;
import io.github.astroryan.commerce.cafe24.http.Cafe24PagingLimits;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.InventoryExtension;
import io.github.astroryan.commerce.extension.PlatformExtension;
import io.github.astroryan.commerce.extension.RequestScopeExtension;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Location;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.paging.OffsetCursor;
import io.github.astroryan.commerce.paging.Page;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

/**
 * The unified API of one Cafe24 mall, on the generated Admin client. {@link Cafe24Capabilities} is
 * the table of what it supports.
 *
 * <p><b>Requests per operation.</b> Cafe24 sends no currency with a product or a variant, so the
 * first operation of a mall that returns a price reads the mall's shops once ({@code GET /shops});
 * the answer is kept for the life of the {@link Cafe24} object. Beyond that:
 * <ul>
 *   <li>{@code products().create}: the product, then a read with its variants; a third request, an
 *       update of the one variant, when the request's variant has a SKU or a {@code Cafe24Variant}.
 *       Not atomic: when a later request fails the product exists, and the failure is the caller's
 *       answer; nothing is deleted.</li>
 *   <li>{@code products().update}: the update, then a read with the variants.</li>
 *   <li>{@code variants().update}: a read of the product (the variant's price is written as the
 *       difference to the product's price), then the update.</li>
 *   <li>{@code orders().list}: the first page of each date window is preceded by a count of the
 *       window ({@link Cafe24OrderWindow}).</li>
 *   <li>{@code orders().cancel}: the cancellation, then a read of the order. Cafe24 is told to cancel
 *       the payment at the payment gateway only when the request says {@code refund = true}.</li>
 *   <li>Everything else: one request.</li>
 * </ul>
 *
 * <p><b>Retries.</b> None here. The call pipeline sends a throttled call again when Cafe24 asks for
 * a wait of at most 30 seconds; a longer wait fails the call with {@code RateLimitedException} and
 * its {@code retryAfter()}, and nothing is sent to the mall while that wait lasts. No write is sent
 * again after an HTTP 5xx or a timeout: read the resource back before repeating a write (a product
 * by its custom product code, a shipment by {@code fulfillments().list}).
 *
 * <p><b>Shop.</b> A request or query with {@code scope(Cafe24Shop.of(n))} is for shop {@code n}.
 * Operations that take only IDs ({@code get}, {@code delete}, the variant and inventory reads,
 * {@code fulfillments().list}, {@code storeInfo()}) work on the shop the client is bound to: shop 1
 * for a client of {@code cafe24.adapter()}, shop {@code n} for one of {@code cafe24.adapter(n)}, which
 * is also the shop of a request without a scope. Deleting a variant has no shop in Cafe24's API.
 */
final class Cafe24CommerceClient implements CommerceClient {

    private static final String EMBED_PRODUCT = "variants";
    private static final String EMBED_ORDER = "items,receivers,buyer";
    /** Cafe24's own default of {@code limit}; sent explicitly, because a full page decides whether a next one exists. */
    private static final int DEFAULT_PAGE_SIZE = 10;

    private final StoreRef store;
    private final Cafe24AdminApi api;
    private final Mono<List<Cafe24Views.Shop>> shops;
    private final Clock clock;
    private final Cafe24Mapping mapping;
    private final com.fasterxml.jackson.databind.ObjectMapper mapper;
    private final BiConsumer<Platform, Class<?>> ignored;
    private final Capabilities capabilities = Cafe24Capabilities.TABLE;

    /** The shop of every operation without a scope of its own; null for Cafe24's default, shop 1. */
    private final Integer boundShop;
    /** Where an order list without {@code createdAfter} stops. */
    private final Instant ordersSince;

    /**
     * @param shops       the shops of the mall, read once and kept by the adapter
     * @param boundShop   the shop this client works on, or null for Cafe24's default
     * @param ordersSince the moment before which the mall has no order, or null when the app did not say
     */
    Cafe24CommerceClient(StoreRef store, Cafe24AdminApi api, CommerceRuntime runtime, Mono<List<Cafe24Views.Shop>> shops,
                         Clock clock, Integer boundShop, Instant ordersSince) {
        this.store = store;
        this.api = api;
        this.shops = shops;
        this.clock = clock;
        this.boundShop = boundShop;
        this.ordersSince = ordersSince != null && ordersSince.isAfter(Cafe24OrderWindow.EARLIEST) ? ordersSince
            : Cafe24OrderWindow.EARLIEST;
        this.mapper = runtime.mapper();
        this.mapping = new Cafe24Mapping(store, mapper);
        this.ignored = CommerceListener.extensionIgnored(runtime.listeners());
    }

    @Override
    public StoreRef store() {
        return store;
    }

    @Override
    public Capabilities capabilities() {
        return capabilities;
    }

    @Override
    public <N> N unwrap(Class<N> nativeClientType) {
        if (nativeClientType.isInstance(api)) {
            return nativeClientType.cast(api);
        }
        throw new IllegalArgumentException("Cafe24 has no native client of type " + nativeClientType.getName()
            + "; the unified client gives " + Cafe24AdminApi.class.getName()
            + " (the Front and Customer clients are on the Cafe24 entry class)");
    }

    // --- what every operation goes through ---

    /** Refuses an unsupported operation; otherwise runs the body, which validates before it sends. */
    private <T> Mono<T> call(Capability capability, Supplier<Mono<T>> body) {
        return Mono.defer(() -> capabilities.supports(capability) ? body.get() : Mono.error(unsupported(capability)));
    }

    private <T> Flux<T> callMany(Capability capability, Supplier<Flux<T>> body) {
        return Flux.defer(() -> capabilities.supports(capability) ? body.get() : Flux.error(unsupported(capability)));
    }

    private CommerceException unsupported(Capability capability) {
        return new UnsupportedCapabilityException(Platform.CAFE24, capability,
            capability + " is not supported on Cafe24: " + capabilities.describe(capability).note());
    }

    private CommerceException unsupportedFilter(Capability capability, String filter, String why) {
        return new UnsupportedCapabilityException(Platform.CAFE24, capability,
            "Cafe24 cannot apply the filter " + filter + ": " + why);
    }

    /** A product that was created, and a later step of the same create that was not done. */
    private CommerceException partlyCreated(String productId, String whatWasNotDone, Throwable cause) {
        String reason = cause == null ? "" : " (" + cause.getMessage() + ")";
        return CommerceException.builder(ErrorKind.PARTIAL_WRITE, "Product " + productId + " was created, but "
                + whatWasNotDone + reason + ". Do not create it again: read product " + productId
                + " and finish it with products().update or variants().update")
            .store(store).resourceId(productId).cause(cause).build();
    }

    private CommerceException invalid(String field, String message) {
        return CommerceException.builder(ErrorKind.VALIDATION, field + ": " + message).store(store)
            .fieldErrors(List.of(new FieldError(field, message, null))).build();
    }

    private static String field(Class<? extends PlatformExtension> extension, String field) {
        return Extensions.fieldName(extension, field);
    }

    /** {@code get} of a resource Cafe24 answers 404 for completes empty. */
    private static <T> Mono<T> emptyWhenMissing(Mono<T> read) {
        return read.onErrorResume(CommerceException.class,
            failure -> failure.kind() == ErrorKind.NOT_FOUND ? Mono.empty() : Mono.error(failure));
    }

    /**
     * The shop of the request's scope, else the shop this client is bound to, else null for Cafe24's default;
     * reports the scopes of other platforms.
     */
    private Integer shop(Extensions<RequestScopeExtension> scope) {
        return scope.select(Platform.CAFE24, Cafe24Shop.class, ignored).map(Cafe24Shop::shopNo).orElse(boundShop);
    }

    /** The currency of a shop's prices. */
    private Mono<String> currency(Integer shopNo) {
        int wanted = shopNo == null ? 1 : shopNo;
        return shops.flatMap(all -> all.stream()
            .filter(shop -> shop.shopNo() != null && shop.shopNo() == wanted && shop.currencyCode() != null)
            .findFirst().map(shop -> Mono.just(shop.currencyCode()))
            .orElseGet(() -> Mono.error(invalid(field(Cafe24Shop.class, "shopNo"), "the mall has no shop " + wanted))));
    }

    private Integer productNo(String productId) {
        try {
            return Integer.valueOf(productId);
        } catch (NumberFormatException e) {
            throw invalid("productId", "a Cafe24 product number is a whole number: " + productId);
        }
    }

    /**
     * A request body: {@code {"shop_no": …, "request": {…}}} as the generated body class.
     *
     * @param required the body class's {@code requireRequiredMembers}: a body that is converted from a map does
     *                 not pass through {@code Builder.build()}, so the members the specification requires are
     *                 checked here, before anything is sent
     */
    private <B> B body(Map<String, Object> request, Integer shopNo, Class<B> type, UnaryOperator<B> required) {
        Map<String, Object> body = new LinkedHashMap<>();
        if (shopNo != null) {
            body.put("shop_no", shopNo);
        }
        body.put("request", request);
        return required.apply(mapper.convertValue(body, type));
    }

    private static void put(Map<String, Object> request, String name, Object value) {
        if (value != null) {
            request.put(name, value);
        }
    }

    private void sameCurrency(String fieldName, Money money, String currency) {
        if (money != null && !money.currency().equals(currency)) {
            throw invalid(fieldName, "the shop's currency is " + currency + ", not " + money.currency());
        }
    }

    private static <T> Page<T> keysetPage(List<T> items, int limit, String lastId) {
        return new Page<>(items, items.size() < limit ? null : new OffsetCursor(0, lastId, null).encode());
    }

    // --- products ---

    private Mono<Product> readProduct(Integer productNo, Integer shopNo, String currency) {
        return api.productProducts().getProductsByProductNo(GetProductsByProductNoRequest.builder().productNo(productNo)
                .shopNo(shopNo).embed(EMBED_PRODUCT).build())
            .map(response -> mapping.product(mapping.view(response.getProduct(), Cafe24Views.Product.class), currency));
    }

    @Override
    public ProductOperations products() {
        return new ProductOperations() {
            @Override
            public Mono<Product> get(String productId) {
                return call(Capability.PRODUCT_GET, () -> {
                    Integer productNo = productNo(productId);
                    return currency(boundShop).flatMap(currency -> emptyWhenMissing(readProduct(productNo, boundShop, currency)));
                });
            }

            @Override
            public Mono<Page<Product>> list(ProductQuery query) {
                return call(Capability.PRODUCT_LIST, () -> {
                    Integer shopNo = shop(query.scope());
                    int limit = Cafe24PagingLimits.ADMIN_PRODUCTS.limit(query.pageSize() == null ? DEFAULT_PAGE_SIZE : query.pageSize());
                    // Paged by the product number, not by offset, which stops at Cafe24PagingLimits.ADMIN_PRODUCTS.maxOffset()
                    String after = query.cursor() == null ? "0" : OffsetCursor.decode(query.cursor()).windowStart();
                    GetProductsRequest request = GetProductsRequest.builder().shopNo(shopNo).sinceProductNo(new BigDecimal(after))
                        .embed(EMBED_PRODUCT).limit(limit).build();
                    return currency(shopNo).flatMap(currency -> api.productProducts().getProducts(request).map(response -> {
                        List<Cafe24Views.Product> rows = mapping.views(response.getProducts(), Cafe24Views.Product.class);
                        return keysetPage(rows.stream().map(row -> mapping.product(row, currency)).toList(), limit,
                            rows.isEmpty() ? null : rows.get(rows.size() - 1).productNo());
                    }));
                });
            }

            @Override
            public Mono<Product> create(CreateProduct request) {
                return call(Capability.PRODUCT_CREATE, () -> {
                    Optional<Cafe24Product> extension = request.extensions().select(Platform.CAFE24, Cafe24Product.class, ignored);
                    Integer shopNo = shop(request.scope());
                    CreateVariant only = request.variants().isEmpty() ? null : request.variants().get(0);
                    Optional<Cafe24Variant> variantExtension = Optional.empty();
                    for (CreateVariant variant : request.variants()) {
                        variantExtension = variant.extensions().select(Platform.CAFE24, Cafe24Variant.class, ignored);
                        variant.scope().reportIgnored(Platform.CAFE24, ignored);
                    }
                    if (extension.map(Cafe24Product::supplyPrice).isEmpty()) {
                        throw invalid(field(Cafe24Product.class, "supplyPrice"), "is required on create");
                    }
                    if (request.title() == null || request.title().isBlank()) {
                        throw invalid("title", "is required");
                    }
                    if (shopNo != null && shopNo != 1) {
                        throw invalid(field(Cafe24Shop.class, "shopNo"), "Cafe24 creates a product in shop 1; it has no shop of its own");
                    }
                    refuseProductFields(request.handle(), request.vendor());
                    if (!request.images().isEmpty()) {
                        throw invalid("images", "Cafe24 takes an image it has stored, not a URL: upload with the native client");
                    }
                    if (request.variants().size() > 1) {
                        throw invalid("variants", "Cafe24 makes the variants from the product's options: send the options, "
                            + "at most one variant for the price, and change each variant with variants().update");
                    }
                    Cafe24Variant ofVariant = variantExtension.orElse(null);
                    boolean writesVariant = only != null && (only.sku() != null || ofVariant != null);
                    if (only != null) {
                        refuseVariantFields("variants[0].", only.barcode(), only.compareAtPrice(), only.optionValues());
                        if (writesVariant && !request.options().isEmpty()) {
                            throw invalid("variants[0]", "a SKU or a Cafe24Variant can be set on create only for a product "
                                + "without options; with options use variants().update on each variant");
                        }
                    }
                    Map<String, Object> product = new LinkedHashMap<>();
                    put(product, "product_name", request.title());
                    put(product, "description", request.descriptionHtml());
                    put(product, "price", only == null || only.price() == null ? null : only.price().amount());
                    writeStatus(product, request.status(), extension.get());
                    put(product, "product_tag", request.tags().isEmpty() ? null : request.tags());
                    if (!request.options().isEmpty()) {
                        product.put("has_option", "T");
                        List<Map<String, Object>> options = new ArrayList<>();
                        for (ProductOption option : request.options()) {
                            options.add(Map.of("name", option.name(), "value", option.values()));
                        }
                        product.put("options", options);
                    }
                    writeExtension(product, extension.get());
                    if (extension.get().categoryNos() != null) {
                        product.put("add_category_no", extension.get().categoryNos().stream()
                            .map(number -> Map.of("category_no", number)).toList());
                    }
                    PostProductsRequest post = PostProductsRequest.builder().body(body(product, null, PostProductsBody.class, PostProductsBody::requireRequiredMembers)).build();
                    return currency(null).flatMap(currency -> {
                        sameCurrency("variants[0].price", only == null ? null : only.price(), currency);
                        // After the POST the product exists. Whatever fails from here on is reported with its number
                        // and with what was not done: the caller reads that product instead of creating a second one
                        return api.productProducts().postProducts(post).flatMap(created -> {
                            String createdId = String.valueOf(created.getProduct().getProductNo());
                            return readProduct(created.getProduct().getProductNo(), null, currency)
                                .onErrorMap(failure -> partlyCreated(createdId, "it could not be read back"
                                    + (writesVariant ? ", and the SKU and the variant fields of the request were not written" : ""), failure))
                                .flatMap(read -> {
                                    if (!writesVariant) {
                                        return Mono.just(read);
                                    }
                                    if (read.variants().size() != 1) {
                                        return Mono.error(partlyCreated(createdId, "the SKU and the variant fields of the request "
                                            + "were not written: Cafe24 shows " + read.variants().size() + " variants for it, and "
                                            + "they are written to the one variant of a product without options", null));
                                    }
                                    Map<String, Object> change = new LinkedHashMap<>();
                                    put(change, "custom_variant_code", only.sku());
                                    writeExtension(change, ofVariant);
                                    return putVariant(read.id(), read.variants().get(0), change, null, currency)
                                        .onErrorMap(failure -> partlyCreated(createdId, "writing the SKU and the variant fields "
                                            + "of the request failed", failure))
                                        .map(variant -> read.toBuilder().variants(List.of(variant)).build());
                                });
                        });
                    });
                });
            }

            @Override
            public Mono<Product> update(String productId, UpdateProduct request) {
                return call(Capability.PRODUCT_UPDATE, () -> {
                    Optional<Cafe24Product> extension = request.extensions().select(Platform.CAFE24, Cafe24Product.class, ignored);
                    Integer shopNo = shop(request.scope());
                    Integer productNo = productNo(productId);
                    refuseProductFields(request.handle(), request.vendor());
                    if (extension.map(Cafe24Product::categoryNos).isPresent()) {
                        throw invalid(field(Cafe24Product.class, "categoryNos"), "is written on create only; on an update "
                            + "add and remove categories with the native client (add_category_no, delete_category_no)");
                    }
                    Map<String, Object> product = new LinkedHashMap<>();
                    put(product, "product_name", request.title());
                    put(product, "description", request.descriptionHtml());
                    writeStatus(product, request.status(), extension.orElse(null));
                    put(product, "product_tag", request.tags());
                    extension.ifPresent(own -> writeExtension(product, own));
                    PutProductsByProductNoRequest put = PutProductsByProductNoRequest.builder().productNo(productNo)
                        .body(body(product, shopNo, PutProductsByProductNoBody.class, PutProductsByProductNoBody::requireRequiredMembers)).build();
                    return currency(shopNo).flatMap(currency -> api.productProducts().putProductsByProductNo(put)
                        .then(Mono.defer(() -> readProduct(productNo, shopNo, currency))));
                });
            }

            @Override
            public Mono<Void> delete(String productId) {
                return call(Capability.PRODUCT_DELETE, () -> api.productProducts().deleteProductsByProductNo(
                    DeleteProductsByProductNoRequest.builder().productNo(productNo(productId)).shopNo(boundShop).build()).then());
            }
        };
    }

    private void refuseProductFields(String handle, String vendor) {
        if (handle != null) {
            throw invalid("handle", "Cafe24 has no handle");
        }
        if (vendor != null) {
            throw invalid("vendor", "Cafe24 names a brand by a code: set Cafe24Product.brandCode");
        }
    }

    /** The two flags of Cafe24 for the unified status; a flag set in the extension wins. */
    private void writeStatus(Map<String, Object> product, ProductStatus status, Cafe24Product extension) {
        if (status == ProductStatus.ARCHIVED || status == ProductStatus.UNKNOWN) {
            throw invalid("status", "Cafe24 has ACTIVE (shown and on sale) and DRAFT only, not " + status);
        }
        String flag = status == null ? null : status == ProductStatus.ACTIVE ? "T" : "F";
        put(product, "display", extension != null && extension.display() != null ? extension.display() : flag);
        put(product, "selling", extension != null && extension.selling() != null ? extension.selling() : flag);
    }

    private static void writeExtension(Map<String, Object> product, Cafe24Product extension) {
        put(product, "supply_price", extension.supplyPrice());
        put(product, "retail_price", extension.retailPrice());
        put(product, "tax_type", extension.taxType());
        put(product, "tax_rate", extension.taxRate());
        put(product, "custom_product_code", extension.customProductCode());
        put(product, "brand_code", extension.brandCode());
        put(product, "manufacturer_code", extension.manufacturerCode());
        put(product, "supplier_code", extension.supplierCode());
        put(product, "hscode", extension.hscode());
        put(product, "product_condition", extension.productCondition());
        put(product, "eng_product_name", extension.engProductName());
    }

    // --- variants ---

    private void refuseVariantFields(String prefix, String barcode, Money compareAtPrice, List<?> optionValues) {
        if (barcode != null) {
            throw invalid(prefix + "barcode", "a Cafe24 variant has no barcode");
        }
        if (compareAtPrice != null) {
            throw invalid(prefix + "compareAtPrice", "a Cafe24 variant has no second price; the product has Cafe24Product.retailPrice");
        }
        if (optionValues != null && !optionValues.isEmpty()) {
            throw invalid(prefix + "optionValues", "the option values of a Cafe24 variant come from the product's options");
        }
    }

    private static void writeExtension(Map<String, Object> variant, Cafe24Variant extension) {
        if (extension != null) {
            put(variant, "additional_amount", extension.additionalAmount());
            put(variant, "use_inventory", extension.useInventory());
            put(variant, "display", extension.display());
            put(variant, "selling", extension.selling());
        }
    }

    /** Sends the change of one variant and reads the variant from the answer. */
    private Mono<Variant> putVariant(String productId, Variant current, Map<String, Object> change, Integer shopNo, String currency) {
        BigDecimal productPrice = current.price().amount().subtract(current.extension(Cafe24Variant.class)
            .map(Cafe24Variant::additionalAmount).orElse(BigDecimal.ZERO));
        return api.productProducts().putProductsByProductNoVariantsByVariantCode(
                PutProductsByProductNoVariantsByVariantCodeRequest.builder().productNo(productId).variantCode(current.id())
                    .body(body(change, shopNo, PutProductsByProductNoVariantsByVariantCodeBody.class,
                        PutProductsByProductNoVariantsByVariantCodeBody::requireRequiredMembers)).build())
            .map(response -> mapping.variant(productId, productPrice,
                mapping.view(response.getVariant(), Cafe24Views.Variant.class), currency));
    }

    @Override
    public VariantOperations variants() {
        return new VariantOperations() {
            @Override
            public Flux<Variant> list(String productId) {
                return callMany(Capability.VARIANT_LIST, () -> {
                    Integer productNo = productNo(productId);
                    return currency(boundShop).flatMap(currency -> readProduct(productNo, boundShop, currency))
                        .flatMapIterable(Product::variants);
                });
            }

            @Override
            public Mono<Variant> get(String productId, String variantId) {
                return call(Capability.VARIANT_GET, () -> {
                    Integer productNo = productNo(productId);
                    return currency(boundShop).flatMap(currency -> emptyWhenMissing(readProduct(productNo, boundShop, currency)))
                        .flatMap(product -> Mono.justOrEmpty(product.variants().stream()
                            .filter(variant -> variant.id().equals(variantId)).findFirst()));
                });
            }

            @Override
            public Mono<Variant> create(String productId, CreateVariant request) {
                return call(Capability.VARIANT_CREATE, Mono::empty);
            }

            @Override
            public Mono<Variant> update(String productId, String variantId, UpdateVariant request) {
                return call(Capability.VARIANT_UPDATE, () -> {
                    Optional<Cafe24Variant> extension = request.extensions().select(Platform.CAFE24, Cafe24Variant.class, ignored);
                    Integer shopNo = shop(request.scope());
                    Integer productNo = productNo(productId);
                    refuseVariantFields("", request.barcode(), request.compareAtPrice(), request.optionValues());
                    return currency(shopNo).flatMap(currency -> {
                        sameCurrency("price", request.price(), currency);
                        return readProduct(productNo, shopNo, currency).flatMap(product -> {
                            Variant current = product.variants().stream().filter(variant -> variant.id().equals(variantId))
                                .findFirst().orElseThrow(() -> CommerceException.builder(ErrorKind.NOT_FOUND,
                                    "variant " + variantId + " of product " + productId + " does not exist").store(store).build());
                            Map<String, Object> change = new LinkedHashMap<>();
                            put(change, "custom_variant_code", request.sku());
                            writeExtension(change, extension.orElse(null));
                            if (request.price() != null) {
                                // Cafe24 stores what the variant costs more than the product
                                BigDecimal productPrice = current.price().amount().subtract(current.extension(Cafe24Variant.class)
                                    .map(Cafe24Variant::additionalAmount).orElse(BigDecimal.ZERO));
                                change.put("additional_amount", request.price().amount().subtract(productPrice));
                            }
                            return putVariant(productId, current, change, shopNo, currency);
                        });
                    });
                });
            }

            @Override
            public Mono<Void> delete(String productId, String variantId) {
                return call(Capability.VARIANT_DELETE, () -> {
                    productNo(productId);
                    return api.productProducts().deleteProductsByProductNoVariantsByVariantCode(
                        DeleteProductsByProductNoVariantsByVariantCodeRequest.builder().productNo(productId)
                            .variantCode(variantId).build()).then();
                });
            }
        };
    }

    // --- inventory ---

    @Override
    public InventoryOperations inventory() {
        return new InventoryOperations() {
            @Override
            public Flux<InventoryLevel> get(String productId, String variantId) {
                return callMany(Capability.INVENTORY_GET, () -> {
                    productNo(productId);
                    return api.productProducts().getProductsByProductNoVariantsByVariantCodeInventories(
                            GetProductsByProductNoVariantsByVariantCodeInventoriesRequest.builder().productNo(productId)
                                .variantCode(variantId).shopNo(boundShop).build())
                        .map(response -> mapping.level(productId, variantId,
                            mapping.view(response.getInventory(), Cafe24Views.Inventory.class))).flux();
                });
            }

            @Override
            public Mono<InventoryLevel> set(String productId, String variantId, SetInventory request) {
                return call(Capability.INVENTORY_SET, () -> write(productId, variantId, request.locationId(), "quantity",
                    request.quantity(), request.extensions(), request.scope()));
            }

            @Override
            public Mono<InventoryLevel> adjust(String productId, String variantId, AdjustInventory request) {
                return call(Capability.INVENTORY_ADJUST, () -> write(productId, variantId, request.locationId(), "delta",
                    request.delta(), request.extensions(), request.scope()));
            }

            @Override
            public Flux<Location> locations() {
                return callMany(Capability.LOCATION_LIST, Flux::empty);
            }

            private Mono<InventoryLevel> write(String productId, String variantId, String locationId, String fieldName,
                                               Integer value, Extensions<InventoryExtension> extensions,
                                               Extensions<RequestScopeExtension> scope) {
                Optional<Cafe24Inventory> extension = extensions.select(Platform.CAFE24, Cafe24Inventory.class, ignored);
                Integer shopNo = shop(scope);
                productNo(productId);
                if (locationId != null) {
                    throw invalid("locationId", "Cafe24 has no locations: leave it unset");
                }
                if (value == null) {
                    throw invalid(fieldName, "is required");
                }
                Map<String, Object> inventory = new LinkedHashMap<>();
                inventory.put(fieldName.equals("delta") ? "quantity_delta" : "quantity", value);
                extension.ifPresent(own -> {
                    put(inventory, "safety_inventory", own.safetyInventory());
                    put(inventory, "inventory_control_type", own.inventoryControlType());
                    put(inventory, "display_soldout", own.displaySoldout());
                });
                return api.productProducts().putProductsByProductNoVariantsByVariantCodeInventories(
                        PutProductsByProductNoVariantsByVariantCodeInventoriesRequest.builder().productNo(productId)
                            .variantCode(variantId)
                            .body(body(inventory, shopNo, PutProductsByProductNoVariantsByVariantCodeInventoriesBody.class,
                                PutProductsByProductNoVariantsByVariantCodeInventoriesBody::requireRequiredMembers)).build())
                    .map(response -> mapping.level(productId, variantId,
                        mapping.view(response.getInventory(), Cafe24Views.Inventory.class)));
            }
        };
    }

    // --- orders ---

    private Mono<Order> readOrder(String orderId, Integer shopNo) {
        return api.orderOrders().getOrdersByOrderId(GetOrdersByOrderIdRequest.builder().orderId(orderId).shopNo(shopNo)
                .embed(EMBED_ORDER).build())
            .map(response -> mapping.order(mapping.view(response.getOrder(), Cafe24Views.Order.class)));
    }

    @Override
    public OrderOperations orders() {
        return new OrderOperations() {
            @Override
            public Mono<Order> get(String orderId) {
                return call(Capability.ORDER_GET, () -> emptyWhenMissing(readOrder(orderId, boundShop)));
            }

            @Override
            public Mono<Page<Order>> list(OrderQuery query) {
                return call(Capability.ORDER_LIST, () -> {
                    Integer shopNo = shop(query.scope());
                    if (query.updatedAfter() != null) {
                        throw unsupportedFilter(Capability.ORDER_LIST, "updatedAfter", "a Cafe24 order has no time of its last change");
                    }
                    if (query.updatedBefore() != null) {
                        throw unsupportedFilter(Capability.ORDER_LIST, "updatedBefore", "a Cafe24 order has no time of its last change");
                    }
                    if (query.status() != null) {
                        throw unsupportedFilter(Capability.ORDER_LIST, "status",
                            "Cafe24 searches by the status codes of order items, not by whether the order is cancelled");
                    }
                    // Without createdAfter the search goes back to the mall's opening the app named, else to 2003
                    Instant lower = query.createdAfter() == null ? ordersSince
                        : Cafe24OrderWindow.wholeSecond(query.createdAfter(), true);
                    Instant upper = Cafe24OrderWindow.wholeSecond(query.createdBefore() == null ? clock.instant() : query.createdBefore(), false);
                    int limit = Cafe24PagingLimits.ADMIN_ORDERS.limit(query.pageSize() == null ? DEFAULT_PAGE_SIZE : query.pageSize());
                    if (upper.isBefore(lower)) {
                        return Mono.just(new Page<>(List.of(), null));
                    }
                    if (query.cursor() == null) {
                        return page(shopNo, lower, Cafe24OrderWindow.newest(lower, upper), 0, limit);
                    }
                    OffsetCursor cursor = OffsetCursor.decode(query.cursor());
                    return page(shopNo, lower, new Cafe24OrderWindow(Instant.parse(cursor.windowStart()), Instant.parse(cursor.windowEnd())),
                        cursor.position(), limit);
                });
            }

            /** One page of a window. A window is counted before its first page, and halved while paging cannot reach its end. */
            private Mono<Page<Order>> page(Integer shopNo, Instant lower, Cafe24OrderWindow window, long offset, int limit) {
                if (offset > 0) {
                    return rows(shopNo, lower, window, offset, limit);
                }
                Cafe24PagingLimits limits = Cafe24PagingLimits.ADMIN_ORDERS;
                long reach = (long) (limits.maxOffset() / limit) * limit + limit;
                return api.orderOrders().getOrdersCount(GetOrdersCountRequest.builder().shopNo(shopNo)
                        .startDate(window.startDate()).endDate(window.endDate()).build())
                    .flatMap(counted -> {
                        long count = counted.getCount() == null ? 0 : counted.getCount().longValue();
                        if (count == 0) {
                            Cafe24OrderWindow before = window.before(lower);
                            return before == null ? Mono.just(new Page<Order>(List.of(), null)) : page(shopNo, lower, before, 0, limit);
                        }
                        if (count <= reach) {
                            return rows(shopNo, lower, window, 0, limit);
                        }
                        if (window.canHalve()) {
                            return page(shopNo, lower, window.newerHalf(), 0, limit);
                        }
                        return Mono.error(beyondReach(window, count));
                    });
            }

            private Mono<Page<Order>> rows(Integer shopNo, Instant lower, Cafe24OrderWindow window, long offset, int limit) {
                return api.orderOrders().getOrders(GetOrdersRequest.builder().shopNo(shopNo).startDate(window.startDate())
                        .endDate(window.endDate()).embed(EMBED_ORDER).limit(limit).offset((int) offset).build())
                    .flatMap(response -> {
                        List<Order> orders = mapping.views(response.getOrders(), Cafe24Views.Order.class).stream()
                            .map(mapping::order).toList();
                        Cafe24OrderWindow next = window;
                        long nextOffset = offset + limit;
                        if (orders.size() < limit) {
                            next = window.before(lower);
                            nextOffset = 0;
                        } else if (!Cafe24PagingLimits.ADMIN_ORDERS.allows(nextOffset)) {
                            // The window was counted to fit; orders were placed in it since
                            return Mono.error(beyondReach(window, nextOffset));
                        }
                        return Mono.just(new Page<>(orders, next == null ? null
                            : new OffsetCursor(nextOffset, next.start().toString(), next.end().toString()).encode()));
                    });
            }

            private CommerceException beyondReach(Cafe24OrderWindow window, long rows) {
                return CommerceException.builder(ErrorKind.VALIDATION, "Cafe24 pages an order search to offset "
                    + Cafe24PagingLimits.ADMIN_ORDERS.maxOffset() + " only, and the orders from " + window.startDate() + " to "
                    + window.endDate() + " are at least " + rows + ": the rest cannot be read through this list").store(store).build();
            }

            @Override
            public Mono<Order> cancel(String orderId, CancelOrder request) {
                return call(Capability.ORDER_CANCEL, () -> {
                    Integer shopNo = shop(request.scope());
                    if (Boolean.TRUE.equals(request.notifyCustomer())) {
                        throw invalid("notifyCustomer", "a cancellation through Cafe24's API notifies nobody");
                    }
                    Map<String, Object> cancellation = new LinkedHashMap<>();
                    cancellation.put("status", "canceled");
                    // Always sent: the payment gateway is asked to cancel the payment only when the request asks for a refund
                    cancellation.put("payment_gateway_cancel", Boolean.TRUE.equals(request.refund()) ? "T" : "F");
                    put(cancellation, "reason", request.reason());
                    put(cancellation, "recover_inventory", request.restock() == null ? null : request.restock() ? "T" : "F");
                    return api.orderOrders().postOrdersByOrderIdCancellation(PostOrdersByOrderIdCancellationRequest.builder()
                            .orderId(orderId).body(body(cancellation, shopNo, PostOrdersByOrderIdCancellationBody.class,
                                PostOrdersByOrderIdCancellationBody::requireRequiredMembers)).build())
                        .then(Mono.defer(() -> readOrder(orderId, shopNo)));
                });
            }
        };
    }

    // --- fulfillments ---

    @Override
    public FulfillmentOperations fulfillments() {
        return new FulfillmentOperations() {
            @Override
            public Flux<Fulfillment> list(String orderId) {
                return callMany(Capability.FULFILLMENT_LIST, () -> api.orderOrders().getOrdersByOrderIdShipments(
                        GetOrdersByOrderIdShipmentsRequest.builder().orderId(orderId).shopNo(boundShop).build())
                    .flatMapIterable(response -> mapping.views(response.getShipments(), Cafe24Views.Shipment.class))
                    .map(shipment -> mapping.fulfillment(orderId, null, shipment)));
            }

            @Override
            public Mono<Fulfillment> create(String orderId, CreateFulfillment request) {
                return call(Capability.FULFILLMENT_CREATE, () -> {
                    Cafe24Fulfillment extension = carrier(request.extensions().select(Platform.CAFE24, Cafe24Fulfillment.class, ignored),
                        "create");
                    Integer shopNo = shop(request.scope());
                    tracking(request.trackingNumber(), request.trackingUrl(), request.notifyCustomer());
                    List<String> items = new ArrayList<>();
                    for (FulfillmentLine line : request.lines()) {
                        if (line.quantity() != null) {
                            throw invalid("lines.quantity", "Cafe24 ships an order item whole: leave the quantity unset");
                        }
                        items.add(line.orderLineId());
                    }
                    Map<String, Object> shipment = new LinkedHashMap<>();
                    shipment.put("tracking_no", request.trackingNumber());
                    shipment.put("shipping_company_code", extension.shippingCompanyCode());
                    shipment.put("status", "shipping");
                    put(shipment, "order_item_code", items.isEmpty() ? null : items);
                    put(shipment, "carrier_id", extension.carrierId());
                    return api.orderOrders().postOrdersByOrderIdShipments(PostOrdersByOrderIdShipmentsRequest.builder()
                            .orderId(orderId).body(body(shipment, shopNo, PostOrdersByOrderIdShipmentsBody.class,
                                PostOrdersByOrderIdShipmentsBody::requireRequiredMembers)).build())
                        .flatMap(response -> Mono.justOrEmpty(mapping.views(response.getShipments(), Cafe24Views.Shipment.class)
                            .stream().findFirst()))
                        .map(created -> mapping.fulfillment(orderId, null, created));
                });
            }

            @Override
            public Mono<Fulfillment> updateTracking(String orderId, String fulfillmentId, UpdateTracking request) {
                return call(Capability.FULFILLMENT_UPDATE_TRACKING, () -> {
                    Cafe24Fulfillment extension = carrier(request.extensions().select(Platform.CAFE24, Cafe24Fulfillment.class, ignored),
                        "a tracking update");
                    Integer shopNo = shop(request.scope());
                    tracking(request.trackingNumber(), request.trackingUrl(), request.notifyCustomer());
                    Map<String, Object> shipment = new LinkedHashMap<>();
                    shipment.put("tracking_no", request.trackingNumber());
                    shipment.put("shipping_company_code", extension.shippingCompanyCode());
                    return api.orderOrders().putOrdersByOrderIdShipmentsByShippingCode(
                            PutOrdersByOrderIdShipmentsByShippingCodeRequest.builder().orderId(orderId).shippingCode(fulfillmentId)
                                .body(body(shipment, shopNo, PutOrdersByOrderIdShipmentsByShippingCodeBody.class,
                                    PutOrdersByOrderIdShipmentsByShippingCodeBody::requireRequiredMembers)).build())
                        .map(response -> mapping.fulfillment(orderId, fulfillmentId,
                            mapping.view(response.getShipment(), Cafe24Views.Shipment.class)));
                });
            }

            private Cafe24Fulfillment carrier(Optional<Cafe24Fulfillment> extension, String operation) {
                return extension.filter(own -> own.shippingCompanyCode() != null && !own.shippingCompanyCode().isBlank())
                    .orElseThrow(() -> invalid(field(Cafe24Fulfillment.class, "shippingCompanyCode"), "is required on " + operation));
            }

            /** {@code trackingCompany} is not checked: on Cafe24 the carrier is the code of the extension. */
            private void tracking(String trackingNumber, String trackingUrl, Boolean notifyCustomer) {
                if (trackingNumber == null || trackingNumber.isBlank()) {
                    throw invalid("trackingNumber", "Cafe24 takes a shipment only with its tracking number");
                }
                if (trackingUrl != null) {
                    throw invalid("trackingUrl", "Cafe24 derives the tracking page from the carrier");
                }
                if (Boolean.TRUE.equals(notifyCustomer)) {
                    throw invalid("notifyCustomer", "Cafe24's API has no switch for the notification");
                }
            }
        };
    }

    // --- customers ---

    @Override
    public CustomerOperations customers() {
        return new CustomerOperations() {
            @Override
            public Mono<Customer> get(String customerId) {
                return call(Capability.CUSTOMER_GET, () -> emptyWhenMissing(api.privacyCustomersprivacy()
                    .getCustomersprivacyByMemberId(GetCustomersprivacyByMemberIdRequest.builder().memberId(customerId)
                        .shopNo(boundShop).build()))
                    .flatMap(response -> Mono.justOrEmpty(mapping.view(response.getCustomersprivacy(), Cafe24Views.Customer.class)))
                    .map(mapping::customer));
            }

            @Override
            public Mono<Page<Customer>> list(CustomerQuery query) {
                return call(Capability.CUSTOMER_LIST, () -> {
                    Integer shopNo = shop(query.scope());
                    int limit = Cafe24PagingLimits.ADMIN_CUSTOMERS_PRIVACY.limit(query.pageSize() == null ? DEFAULT_PAGE_SIZE : query.pageSize());
                    // Paged by the member ID of the last row, which Cafe24 documents as its cursor; never by offset
                    String after = query.cursor() == null ? null : OffsetCursor.decode(query.cursor()).windowStart();
                    return api.privacyCustomersprivacy().getCustomersprivacy(GetCustomersprivacyRequest.builder().shopNo(shopNo)
                            .sinceMemberId(after).limit(limit).build())
                        .map(response -> {
                            List<Cafe24Views.Customer> rows = mapping.views(response.getCustomersprivacy(), Cafe24Views.Customer.class);
                            return keysetPage(rows.stream().map(mapping::customer).toList(), limit,
                                rows.isEmpty() ? null : rows.get(rows.size() - 1).memberId());
                        });
                });
            }

            @Override
            public Mono<Customer> create(CreateCustomer request) {
                return call(Capability.CUSTOMER_CREATE, Mono::empty);
            }

            @Override
            public Mono<Customer> update(String customerId, UpdateCustomer request) {
                return call(Capability.CUSTOMER_UPDATE, Mono::empty);
            }

            @Override
            public Mono<Void> delete(String customerId) {
                return call(Capability.CUSTOMER_DELETE, () -> api.customerCustomers().deleteCustomersByMemberId(
                    DeleteCustomersByMemberIdRequest.builder().memberId(customerId).shopNo(boundShop).build()).then());
            }
        };
    }

    // --- webhooks, store ---

    @Override
    public WebhookSubscriptionOperations webhooks() {
        return new WebhookSubscriptionOperations() {
            @Override
            public Flux<WebhookSubscription> list() {
                return callMany(Capability.WEBHOOK_LIST, Flux::empty);
            }

            @Override
            public Mono<WebhookSubscription> subscribe(WebhookTopic topic, URI address) {
                return call(Capability.WEBHOOK_SUBSCRIBE, Mono::empty);
            }

            @Override
            public Mono<Void> unsubscribe(String subscriptionId) {
                return call(Capability.WEBHOOK_UNSUBSCRIBE, Mono::empty);
            }
        };
    }

    @Override
    public StoreOperations storeInfo() {
        return () -> call(Capability.STORE_GET, () -> api.storeShops().getShops().flatMap(response -> {
            List<Cafe24Views.Shop> all = mapping.views(response.getShops(), Cafe24Views.Shop.class);
            if (boundShop != null) {
                return all.stream().filter(shop -> boundShop.equals(shop.shopNo())).findFirst().map(Mono::just)
                    .orElseGet(() -> Mono.error(CommerceException.builder(ErrorKind.NOT_FOUND,
                        "the mall has no shop " + boundShop).store(store).build()));
            }
            // The mall's default shop; shop 1 when none is marked
            return Mono.justOrEmpty(all.stream().filter(shop -> "T".equals(shop.isDefault())).findFirst()
                .or(() -> all.stream().findFirst()));
        }).map(Cafe24Mapping::storeInfo));
    }

    /** The shops of a mall, for the adapter to read once. */
    static Mono<List<Cafe24Views.Shop>> shops(Cafe24AdminApi api, Cafe24Mapping mapping) {
        return Mono.defer(() -> api.storeShops().getShops())
            .map(response -> mapping.views(response.getShops(), Cafe24Views.Shop.class));
    }
}
