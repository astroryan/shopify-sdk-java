package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capabilities;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CapabilitySupport;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.api.CustomerOperations;
import io.github.astroryan.commerce.api.FulfillmentOperations;
import io.github.astroryan.commerce.api.InventoryOperations;
import io.github.astroryan.commerce.api.OrderOperations;
import io.github.astroryan.commerce.api.ProductOperations;
import io.github.astroryan.commerce.api.StoreOperations;
import io.github.astroryan.commerce.api.VariantOperations;
import io.github.astroryan.commerce.api.WebhookSubscriptionOperations;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.graphql.Connection;
import io.github.astroryan.commerce.graphql.Operation;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shopify.admin.ShopifyAdminClient;
import io.github.astroryan.commerce.shopify.rest.ShopifyRestClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * The unified API of one Shopify store, on the Admin GraphQL API of version 2026-10. Every operation
 * is one or more generated operations sent through {@link ShopifyAdminClient}, so the cost limit, the
 * cost throttle, token refresh and the retry rules of the pipeline apply unchanged; nothing here sends
 * a request a second time.
 *
 * <p>A mutation that Shopify refuses reports it as user errors, which arrive as a
 * {@code ValidationException}; the ones that say "does not exist" become {@code NOT_FOUND} here.
 */
final class ShopifyCommerceClient implements CommerceClient {

    private static final String NATIVE = "ShopifyAdminClient";

    /** Fixed: Shopify offers every unified operation. The notes say what the adapter limits. */
    static final Capabilities CAPABILITIES = Capabilities.builder()
        .supported(Capability.values())
        .limited(Capability.PRODUCT_GET, "shows the first " + ShopifyPageLimits.GET_VARIANTS + " variants and "
            + ShopifyPageLimits.GET_IMAGES + " images; ShopifyProduct.moreVariants says when there are more, and variants().list returns all")
        .limited(Capability.PRODUCT_LIST, "at most " + ShopifyPageLimits.PRODUCTS + " products per page, each with its first "
            + ShopifyPageLimits.LIST_VARIANTS + " variants and " + ShopifyPageLimits.LIST_IMAGES
            + " images: one query may cost 1,000 points. ShopifyProduct.moreVariants says when there are more")
        .limited(Capability.PRODUCT_CREATE, "prices are in the store's currency: another currency is rejected")
        .limited(Capability.VARIANT_CREATE, "prices are in the store's currency: another currency is rejected")
        .limited(Capability.VARIANT_UPDATE, "prices are in the store's currency: another currency is rejected")
        .limited(Capability.INVENTORY_GET, "the levels of the first " + ShopifyPageLimits.INVENTORY_LEVELS + " locations")
        .limited(Capability.INVENTORY_SET, "locationId is required")
        .limited(Capability.INVENTORY_ADJUST, "locationId is required")
        .limited(Capability.ORDER_GET, "shows the first " + ShopifyPageLimits.GET_LINES + " lines; ShopifyOrder.moreLines says when there are more")
        .limited(Capability.ORDER_LIST, "at most " + ShopifyPageLimits.ORDERS + " orders per page, each with its first "
            + ShopifyPageLimits.LIST_LINES + " lines: one query may cost 1,000 points. ShopifyOrder.moreLines says when there are more. "
            + "Newest first; without the scope read_all_orders Shopify shows the orders of the last 60 days only")
        .limited(Capability.ORDER_CANCEL, "the payment is refunded only with refund = true, to the original payment methods "
            + "(an authorized payment is voided either way); the items are restocked only with restock = true; a reason "
            + "that is not one of Shopify's six names is sent as OTHER with the text as the staff note; Shopify cancels "
            + "in a job, and an order whose job has not finished is returned as it is then")
        .limited(Capability.FULFILLMENT_LIST, "the first " + ShopifyPageLimits.FULFILLMENTS + " fulfillments of the order")
        .limited(Capability.FULFILLMENT_CREATE, "what is fulfilled must be at one location; an order split over "
            + "locations is fulfilled per location with " + NATIVE)
        .limited(Capability.CUSTOMER_CREATE, "fullName cannot be set: Shopify derives it from firstName and lastName")
        .limited(Capability.CUSTOMER_UPDATE, "fullName cannot be set: Shopify derives it from firstName and lastName; "
            + "defaultAddress is rejected (addresses have their own mutations in " + NATIVE + ")")
        .limited(Capability.CUSTOMER_LIST, "at most " + ShopifyPageLimits.CUSTOMERS + " customers per page")
        .build();

    private final StoreRef store;
    private final Shopify shopify;
    private final ShopifyAdminClient admin;
    final BiConsumer<Platform, Class<?>> ignored;
    final Supplier<String> idempotencyKeys;
    private final Mono<String> currency;

    /**
     * @param ignored         receives every extension of another platform
     * @param idempotencyKeys makes the key of a mutation that takes one and was given none
     * @param currency        the shop's currency, read once and kept by the adapter
     */
    ShopifyCommerceClient(StoreRef store, Shopify shopify, BiConsumer<Platform, Class<?>> ignored,
                          Supplier<String> idempotencyKeys, Mono<String> currency) {
        this.store = store;
        this.shopify = shopify;
        this.admin = shopify.admin(store);
        this.ignored = ignored;
        this.idempotencyKeys = idempotencyKeys;
        this.currency = currency;
    }

    @Override
    public StoreRef store() {
        return store;
    }

    @Override
    public Capabilities capabilities() {
        return CAPABILITIES;
    }

    @Override
    public ProductOperations products() {
        return new ShopifyProductOperations(this);
    }

    @Override
    public VariantOperations variants() {
        return new ShopifyVariantOperations(this);
    }

    @Override
    public InventoryOperations inventory() {
        return new ShopifyInventoryOperations(this);
    }

    @Override
    public OrderOperations orders() {
        return new ShopifyOrderOperations(this);
    }

    @Override
    public FulfillmentOperations fulfillments() {
        return new ShopifyFulfillmentOperations(this);
    }

    @Override
    public CustomerOperations customers() {
        return new ShopifyCustomerOperations(this);
    }

    @Override
    public WebhookSubscriptionOperations webhooks() {
        return new ShopifyStoreOperations(this);
    }

    @Override
    public StoreOperations storeInfo() {
        return new ShopifyStoreOperations(this);
    }

    /** {@link ShopifyAdminClient} (GraphQL, what this adapter works on) or {@link ShopifyRestClient} of the store. */
    @Override
    public <N> N unwrap(Class<N> nativeClientType) {
        if (nativeClientType == ShopifyAdminClient.class) {
            return nativeClientType.cast(admin);
        }
        if (nativeClientType == ShopifyRestClient.class) {
            return nativeClientType.cast(shopify.rest(store));
        }
        throw new IllegalArgumentException("Shopify has no native client of type " + nativeClientType.getName()
            + "; it has " + ShopifyAdminClient.class.getName() + " and " + ShopifyRestClient.class.getName());
    }

    // ---- what every operation goes through ------------------------------------------------------------------

    /** Refuses an unsupported operation before anything else; otherwise runs the body when the caller subscribes. */
    <T> Mono<T> call(Capability capability, Supplier<Mono<T>> body) {
        return Mono.defer(() -> {
            CapabilitySupport support = CAPABILITIES.describe(capability);
            return support.supported() ? body.get()
                : Mono.error(new UnsupportedCapabilityException(Platform.SHOPIFY, capability, support.note()));
        });
    }

    <T> Flux<T> callMany(Capability capability, Supplier<Flux<T>> body) {
        return Flux.defer(() -> {
            CapabilitySupport support = CAPABILITIES.describe(capability);
            return support.supported() ? body.get()
                : Flux.error(new UnsupportedCapabilityException(Platform.SHOPIFY, capability, support.note()));
        });
    }

    /** Sends a generated operation; a mutation's "does not exist" user error becomes {@code NOT_FOUND}. */
    <T> Mono<T> execute(Operation<T> operation) {
        return admin.execute(operation).onErrorMap(ValidationException.class, this::notFoundOrSame);
    }

    /** One page of a root connection, as a page of the unified API. */
    <N, T> Mono<Page<T>> page(Operation<Connection<N>> operation, Function<N, T> map) {
        return execute(operation)
            .map(connection -> new Page<>(connection.nodes().stream().map(map).toList(), connection.nextCursor()))
            .defaultIfEmpty(new Page<>(List.of(), null));
    }

    /** All nodes of a root connection whose nodes cost one point. */
    <N> Flux<N> all(Operation<Connection<N>> operation) {
        return admin.paginate(operation, ShopifyPageLimits.PLAIN);
    }

    /** For every operation but {@code get}: a resource Shopify answers null for does not exist. */
    <T> Mono<T> required(Mono<T> result, String what) {
        return result.switchIfEmpty(Mono.error(() -> notFound(what)));
    }

    CommerceException notFound(String what) {
        return CommerceException.builder(ErrorKind.NOT_FOUND, "Shopify has no " + what).store(store).build();
    }

    CommerceException invalid(String field, String message) {
        return CommerceException.builder(ErrorKind.VALIDATION, field + " " + message).store(store)
            .fieldErrors(List.of(new FieldError(field, message, null))).build();
    }

    void ignoreForeign(Extensions<?> extensions) {
        extensions.reportIgnored(Platform.SHOPIFY, ignored);
    }

    /**
     * Shopify takes a price as an amount in the shop's currency, without a currency: an amount of another
     * currency would be written as if it were the shop's. Completes when every price is in the shop's
     * currency, and fails on the first that is not. The shop's currency is read once per store, and not at
     * all for a request without a price.
     *
     * @param prices the prices of a request by their field names; a null price is none
     */
    Mono<Void> sameCurrency(Map<String, Money> prices) {
        if (prices.values().stream().allMatch(Objects::isNull)) {
            return Mono.empty();
        }
        return currency.flatMap(ofShop -> {
            for (Map.Entry<String, Money> price : prices.entrySet()) {
                if (price.getValue() != null && !price.getValue().currency().equals(ofShop)) {
                    return Mono.<Void>error(invalid(price.getKey(),
                        "the shop's currency is " + ofShop + ", not " + price.getValue().currency()));
                }
            }
            return Mono.<Void>empty();
        });
    }

    // Shopify answers a mutation on a missing resource with HTTP 200 and a user error; the errors that mean
    // "missing" have a code where the error type has codes, and only a message where it is the plain UserError
    private Throwable notFoundOrSame(ValidationException failure) {
        boolean missing = failure.httpStatus() == 200 && failure.fieldErrors().stream().anyMatch(error -> error.code() != null
            ? error.code().equals("NOT_FOUND") || error.code().endsWith("DOES_NOT_EXIST")
            : error.message() != null && NOT_FOUND_MESSAGE.matcher(error.message()).find());
        return missing ? CommerceException.builder(ErrorKind.NOT_FOUND, failure.getMessage()).store(store)
            .httpStatus(200).platformCode(failure.platformCode()).fieldErrors(failure.fieldErrors())
            .rawBody(failure.rawBody()).cause(failure).build() : failure;
    }

    /** What the plain {@code UserError} of {@code productUpdate}, {@code productDelete}, {@code customerUpdate} … says. */
    private static final java.util.regex.Pattern NOT_FOUND_MESSAGE =
        java.util.regex.Pattern.compile("does not exist|doesn't exist|not found|could not be found", java.util.regex.Pattern.CASE_INSENSITIVE);
}
