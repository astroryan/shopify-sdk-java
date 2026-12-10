package io.github.astroryan.commerce.contract.fake;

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
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.extension.ProductExtension;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Location;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderLine;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.paging.OffsetCursor;
import io.github.astroryan.commerce.paging.Page;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.function.BiConsumer;

/**
 * An adapter for a platform that does not exist: it keeps one store in memory. It proves that the
 * contract scenarios run, and it shows the order every adapter follows in an operation: capability,
 * then extensions and validation, then the request, then the answer. "Sending a request" is a
 * counter here.
 *
 * <p>Not safe for use by several threads.
 */
public final class FakeCommerceClient implements CommerceClient {

    /** What the fake platform supports. */
    public enum Profile {
        /** Every operation, no required extension. */
        FULL,
        /**
         * Product and fulfillment creation require an extension field; variants cannot be created or
         * deleted; there are no locations; orders cannot be filtered by update time; customers
         * cannot be created or updated; tracking cannot be updated; webhooks cannot be managed.
         */
        RESTRICTED
    }

    public static final String LOCATION_ID = "location-1";
    public static final String CURRENCY = "KRW";

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final StoreRef store;
    private final boolean restricted;
    private final Capabilities capabilities;
    private final BiConsumer<Platform, Class<?>> ignored;

    private final Map<String, Product> products = new LinkedHashMap<>();
    private final Map<String, Order> orders = new LinkedHashMap<>();
    private final Map<String, Fulfillment> fulfillments = new LinkedHashMap<>();
    private final Map<String, Customer> customers = new LinkedHashMap<>();
    private final Map<String, WebhookSubscription> subscriptions = new LinkedHashMap<>();
    private Instant clock = Instant.parse("2026-11-01T00:00:00Z");
    private int sequence;
    private int requests;

    /**
     * A store with three products ({@code product-1} to {@code product-3}), three open orders
     * ({@code order-1} to {@code order-3}) and two customers ({@code customer-1}, {@code customer-2}).
     *
     * @param ignored receives every extension of another platform, as {@code CommerceListener.onExtensionIgnored} does
     */
    public FakeCommerceClient(StoreRef store, Profile profile, BiConsumer<Platform, Class<?>> ignored) {
        this.store = store;
        this.restricted = profile == Profile.RESTRICTED;
        this.capabilities = capabilities(profile);
        this.ignored = ignored;
        seed();
    }

    /** How many requests the fake platform has received. */
    public int requestCount() {
        return requests;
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
    public ProductOperations products() {
        return new Products();
    }

    @Override
    public VariantOperations variants() {
        return new Variants();
    }

    @Override
    public InventoryOperations inventory() {
        return new Inventory();
    }

    @Override
    public OrderOperations orders() {
        return new Orders();
    }

    @Override
    public FulfillmentOperations fulfillments() {
        return new Fulfillments();
    }

    @Override
    public CustomerOperations customers() {
        return new Customers();
    }

    @Override
    public WebhookSubscriptionOperations webhooks() {
        return new Webhooks();
    }

    @Override
    public StoreOperations storeInfo() {
        return () -> call(Capability.STORE_GET, () -> {
            send();
            // The restricted platform has no time zone, and does not guess one
            return new StoreInfo("Fake store", "fake.example", CURRENCY, restricted ? null : ZoneId.of("Asia/Seoul"), "ko");
        });
    }

    @Override
    public <N> N unwrap(Class<N> nativeClientType) {
        if (nativeClientType.isInstance(this)) {
            return nativeClientType.cast(this);
        }
        throw new IllegalArgumentException("The fake platform has no native client of type "
                + nativeClientType.getName() + "; it has " + FakeCommerceClient.class.getName());
    }

    private static Capabilities capabilities(Profile profile) {
        Capabilities.Builder table = Capabilities.builder().supported(Capability.values());
        if (profile == Profile.RESTRICTED) {
            String nativeClient = "use the native client";
            table.requires(Capability.PRODUCT_CREATE, FakeProductExtension.class, "FakeProductExtension.supplyCode is required")
                    .unsupported(Capability.VARIANT_CREATE, "variants come from the product's options; " + nativeClient)
                    .unsupported(Capability.VARIANT_DELETE, "variants come from the product's options; " + nativeClient)
                    .limited(Capability.INVENTORY_GET, "no locations: locationId is null")
                    .limited(Capability.INVENTORY_SET, "no locations: a locationId is rejected")
                    .limited(Capability.INVENTORY_ADJUST, "no locations: a locationId is rejected")
                    .unsupported(Capability.LOCATION_LIST, "the platform has no locations")
                    .limited(Capability.ORDER_LIST, "the filters updatedAfter and updatedBefore are unsupported")
                    .requires(Capability.FULFILLMENT_CREATE, FakeFulfillmentExtension.class,
                            "FakeFulfillmentExtension.carrierCode is required")
                    .unsupported(Capability.FULFILLMENT_UPDATE_TRACKING, nativeClient)
                    .unsupported(Capability.CUSTOMER_CREATE, "customers sign up in the storefront")
                    .unsupported(Capability.CUSTOMER_UPDATE, "customers change their own data in the storefront")
                    .unsupported(Capability.WEBHOOK_LIST, "webhooks are configured in the platform's console")
                    .unsupported(Capability.WEBHOOK_SUBSCRIBE, "webhooks are configured in the platform's console")
                    .unsupported(Capability.WEBHOOK_UNSUBSCRIBE, "webhooks are configured in the platform's console");
        }
        return table.build();
    }

    private void seed() {
        for (int i = 1; i <= 3; i++) {
            String id = "product-" + i;
            Variant variant = Variant.builder().store(store).id("variant-" + i).productId(id).sku("SEED-" + i)
                    .price(money("1000")).inventoryQuantity(10).build();
            Instant now = tick();
            products.put(id, Product.builder().store(store).id(id).title("Seeded product " + i)
                    .descriptionHtml("<p>Seeded.</p>").status(ProductStatus.ACTIVE).variants(List.of(variant))
                    .createdAt(now).updatedAt(now).extension(new FakeProductExtension(store.platform(), "SEED")).build());
        }
        for (int i = 1; i <= 2; i++) {
            String id = "customer-" + i;
            Instant now = tick();
            customers.put(id, Customer.builder().store(store).id(id).email("seed" + i + "@example.com")
                    .fullName("Seeded Customer").firstName("Seeded").lastName("Customer").createdAt(now).updatedAt(now)
                    .build());
        }
        for (int i = 1; i <= 3; i++) {
            String id = "order-" + i;
            OrderLine line = OrderLine.builder().id("line-" + i).productId("product-1").variantId("variant-1")
                    .sku("SEED-1").title("Seeded product 1").quantity(2).unitPrice(money("1000")).total(money("2000"))
                    .build();
            Instant now = tick();
            orders.put(id, Order.builder().store(store).id(id).number("#" + (1000 + i)).status(OrderStatus.OPEN)
                    .paymentStatus(PaymentStatus.PAID).fulfillmentStatus(FulfillmentStatus.UNFULFILLED)
                    .currency(CURRENCY).subtotal(money("2000")).shippingTotal(money("0")).taxTotal(money("0"))
                    .total(money("2000")).customerId("customer-1").email("seed1@example.com").lines(List.of(line))
                    .createdAt(now).updatedAt(now).build());
        }
    }

    // --- what every operation goes through ---

    /** Refuses an unsupported operation; otherwise runs the body when the caller subscribes. */
    private <T> Mono<T> call(Capability capability, Callable<T> body) {
        return Mono.defer(() -> {
            CapabilitySupport support = capabilities.describe(capability);
            return support.supported()
                    ? Mono.fromCallable(body)
                    : Mono.error(FakeErrors.unsupported(store, capability, support.note()));
        });
    }

    private <T> Flux<T> callMany(Capability capability, Callable<List<T>> body) {
        return call(capability, body).flatMapIterable(items -> items);
    }

    /** Stands for the HTTP request. Everything before it in an operation is validation. */
    private void send() {
        requests++;
    }

    private <T> T found(T resource, String what) {
        if (resource == null) {
            throw FakeErrors.notFound(store, what);
        }
        return resource;
    }

    private CommerceException invalid(String field, String message) {
        return FakeErrors.validation(store, field, message);
    }

    private void ignoreForeign(Extensions<?> extensions) {
        extensions.reportIgnored(store.platform(), ignored);
    }

    private Instant tick() {
        clock = clock.plusSeconds(60);
        return clock;
    }

    private static Money money(String amount) {
        return Money.of(amount, CURRENCY);
    }

    /** A price is in the store's currency; the amount of another one is not written as if it were. */
    private void sameCurrency(String field, Money price) {
        if (price != null && !price.currency().equals(CURRENCY)) {
            throw invalid(field, "the store's currency is " + CURRENCY + ", not " + price.currency());
        }
    }

    private static long offset(String cursor) {
        return cursor == null ? 0 : OffsetCursor.decode(cursor).position();
    }

    private static <T> Page<T> page(List<T> all, Integer pageSize, long offset) {
        int size = Math.min(pageSize == null ? DEFAULT_PAGE_SIZE : pageSize, MAX_PAGE_SIZE);
        int from = (int) Math.min(offset, all.size());
        int to = Math.min(from + size, all.size());
        return new Page<>(all.subList(from, to), to < all.size() ? OffsetCursor.of(to).encode() : null);
    }

    private Variant variantOf(String productId, String variantId) {
        Product product = products.get(productId);
        if (product == null) {
            return null;
        }
        return product.variants().stream().filter(variant -> variant.id().equals(variantId)).findFirst().orElse(null);
    }

    private void putVariants(Product product, List<Variant> variants) {
        products.put(product.id(), product.toBuilder().variants(variants).updatedAt(tick()).build());
    }

    private void replaceVariant(Variant changed) {
        Product product = products.get(changed.productId());
        putVariants(product, product.variants().stream()
                .map(variant -> variant.id().equals(changed.id()) ? changed : variant).toList());
    }

    private Variant newVariant(String productId, CreateVariant request) {
        return Variant.builder().store(store).id("variant-" + ++sequence).productId(productId).sku(request.sku())
                .barcode(request.barcode()).price(request.price() == null ? money("0") : request.price())
                .compareAtPrice(request.compareAtPrice()).optionValues(request.optionValues()).inventoryQuantity(0)
                .build();
    }

    // --- the domains ---

    private final class Products implements ProductOperations {

        @Override
        public Mono<Product> get(String productId) {
            return call(Capability.PRODUCT_GET, () -> {
                send();
                return products.get(productId);
            });
        }

        @Override
        public Mono<Page<Product>> list(ProductQuery query) {
            return call(Capability.PRODUCT_LIST, () -> {
                ignoreForeign(query.scope());
                long offset = offset(query.cursor());
                send();
                return page(List.copyOf(products.values()), query.pageSize(), offset);
            });
        }

        @Override
        public Mono<Product> create(CreateProduct request) {
            return call(Capability.PRODUCT_CREATE, () -> {
                Optional<FakeProductExtension> extension =
                        request.extensions().select(store.platform(), FakeProductExtension.class, ignored);
                ignoreForeign(request.scope());
                request.variants().forEach(variant -> ignoreForeign(variant.extensions()));
                if (request.title() == null || request.title().isBlank()) {
                    throw invalid("title", "is required");
                }
                String supplyCode = extension.map(FakeProductExtension::supplyCode).orElse(null);
                if (restricted && supplyCode == null) {
                    throw invalid(Extensions.fieldName(FakeProductExtension.class, "supplyCode"), "is required on create");
                }
                for (int i = 0; i < request.variants().size(); i++) {
                    sameCurrency("variants[" + i + "].price", request.variants().get(i).price());
                }
                send();
                String id = "product-" + ++sequence;
                List<Variant> variants = new ArrayList<>();
                for (CreateVariant variant : request.variants()) {
                    variants.add(newVariant(id, variant));
                }
                if (variants.isEmpty()) {
                    variants.add(newVariant(id, CreateVariant.builder().build()));
                }
                Instant now = tick();
                Product product = Product.builder().store(store).id(id).title(request.title())
                        .descriptionHtml(request.descriptionHtml()).handle(request.handle())
                        .status(request.status() == null ? ProductStatus.ACTIVE : request.status())
                        .vendor(request.vendor()).tags(request.tags()).options(request.options()).variants(variants)
                        .images(request.images()).createdAt(now).updatedAt(now)
                        .extension(new FakeProductExtension(store.platform(), supplyCode)).build();
                products.put(id, product);
                return product;
            });
        }

        @Override
        public Mono<Product> update(String productId, UpdateProduct request) {
            return call(Capability.PRODUCT_UPDATE, () -> {
                Optional<FakeProductExtension> extension =
                        request.extensions().select(store.platform(), FakeProductExtension.class, ignored);
                ignoreForeign(request.scope());
                send();
                Product current = found(products.get(productId), "product " + productId);
                Product updated = new Product(store, current.id(),
                        request.title() != null ? request.title() : current.title(),
                        request.descriptionHtml() != null ? request.descriptionHtml() : current.descriptionHtml(),
                        request.handle() != null ? request.handle() : current.handle(),
                        request.status() != null ? request.status() : current.status(),
                        request.vendor() != null ? request.vendor() : current.vendor(),
                        request.tags() != null ? request.tags() : current.tags(),
                        current.options(), current.variants(), current.images(), current.createdAt(), tick(),
                        extension.filter(sent -> sent.supplyCode() != null)
                                .map(sent -> Extensions.<ProductExtension>of(List.of(sent)))
                                .orElse(current.extensions()));
                products.put(productId, updated);
                return updated;
            });
        }

        @Override
        public Mono<Void> delete(String productId) {
            return FakeCommerceClient.this.<Void>call(Capability.PRODUCT_DELETE, () -> {
                send();
                found(products.remove(productId), "product " + productId);
                return null;
            });
        }
    }

    private final class Variants implements VariantOperations {

        @Override
        public Flux<Variant> list(String productId) {
            return callMany(Capability.VARIANT_LIST, () -> {
                send();
                return found(products.get(productId), "product " + productId).variants();
            });
        }

        @Override
        public Mono<Variant> get(String productId, String variantId) {
            return call(Capability.VARIANT_GET, () -> {
                send();
                return variantOf(productId, variantId);
            });
        }

        @Override
        public Mono<Variant> create(String productId, CreateVariant request) {
            return call(Capability.VARIANT_CREATE, () -> {
                ignoreForeign(request.extensions());
                ignoreForeign(request.scope());
                sameCurrency("price", request.price());
                send();
                Product product = found(products.get(productId), "product " + productId);
                Variant created = newVariant(productId, request);
                List<Variant> variants = new ArrayList<>(product.variants());
                variants.add(created);
                putVariants(product, variants);
                return created;
            });
        }

        @Override
        public Mono<Variant> update(String productId, String variantId, UpdateVariant request) {
            return call(Capability.VARIANT_UPDATE, () -> {
                ignoreForeign(request.extensions());
                ignoreForeign(request.scope());
                sameCurrency("price", request.price());
                send();
                Variant.Builder changed = found(variantOf(productId, variantId), "variant " + variantId).toBuilder();
                if (request.sku() != null) {
                    changed.sku(request.sku());
                }
                if (request.barcode() != null) {
                    changed.barcode(request.barcode());
                }
                if (request.price() != null) {
                    changed.price(request.price());
                }
                if (request.compareAtPrice() != null) {
                    changed.compareAtPrice(request.compareAtPrice());
                }
                if (request.optionValues() != null) {
                    changed.optionValues(request.optionValues());
                }
                Variant updated = changed.build();
                replaceVariant(updated);
                return updated;
            });
        }

        @Override
        public Mono<Void> delete(String productId, String variantId) {
            return FakeCommerceClient.this.<Void>call(Capability.VARIANT_DELETE, () -> {
                send();
                found(variantOf(productId, variantId), "variant " + variantId);
                Product product = products.get(productId);
                putVariants(product, product.variants().stream().filter(variant -> !variant.id().equals(variantId)).toList());
                return null;
            });
        }
    }

    private final class Inventory implements InventoryOperations {

        @Override
        public Flux<InventoryLevel> get(String productId, String variantId) {
            return callMany(Capability.INVENTORY_GET, () -> {
                send();
                return List.of(level(found(variantOf(productId, variantId), "variant " + variantId)));
            });
        }

        @Override
        public Mono<InventoryLevel> set(String productId, String variantId, SetInventory request) {
            return call(Capability.INVENTORY_SET, () -> {
                ignoreForeign(request.extensions());
                ignoreForeign(request.scope());
                checkLocation(request.locationId());
                if (request.quantity() == null) {
                    throw invalid("quantity", "is required");
                }
                send();
                Variant variant = found(variantOf(productId, variantId), "variant " + variantId);
                return storeQuantity(variant, request.quantity());
            });
        }

        @Override
        public Mono<InventoryLevel> adjust(String productId, String variantId, AdjustInventory request) {
            return call(Capability.INVENTORY_ADJUST, () -> {
                ignoreForeign(request.extensions());
                ignoreForeign(request.scope());
                checkLocation(request.locationId());
                if (request.delta() == null) {
                    throw invalid("delta", "is required");
                }
                send();
                Variant variant = found(variantOf(productId, variantId), "variant " + variantId);
                return storeQuantity(variant, variant.inventoryQuantity() + request.delta());
            });
        }

        @Override
        public Flux<Location> locations() {
            return callMany(Capability.LOCATION_LIST, () -> {
                send();
                return List.of(new Location(LOCATION_ID, "Main warehouse"));
            });
        }

        private void checkLocation(String locationId) {
            if (restricted && locationId != null) {
                throw invalid("locationId", "this platform has no locations");
            }
            if (!restricted && !LOCATION_ID.equals(locationId)) {
                throw invalid("locationId", "is required and must be " + LOCATION_ID);
            }
        }

        private InventoryLevel storeQuantity(Variant variant, int quantity) {
            Variant changed = variant.toBuilder().inventoryQuantity(quantity).build();
            replaceVariant(changed);
            return level(changed);
        }

        private InventoryLevel level(Variant variant) {
            return new InventoryLevel(variant.productId(), variant.id(), restricted ? null : LOCATION_ID,
                    variant.inventoryQuantity(), true, Extensions.none());
        }
    }

    private final class Orders implements OrderOperations {

        @Override
        public Mono<Order> get(String orderId) {
            return call(Capability.ORDER_GET, () -> {
                send();
                return orders.get(orderId);
            });
        }

        @Override
        public Mono<Page<Order>> list(OrderQuery query) {
            return call(Capability.ORDER_LIST, () -> {
                ignoreForeign(query.scope());
                if (restricted && query.updatedAfter() != null) {
                    throw FakeErrors.unsupported(store, Capability.ORDER_LIST, "the filter updatedAfter cannot be applied");
                }
                if (restricted && query.updatedBefore() != null) {
                    throw FakeErrors.unsupported(store, Capability.ORDER_LIST, "the filter updatedBefore cannot be applied");
                }
                long offset = offset(query.cursor());
                send();
                List<Order> matching = orders.values().stream()
                        .filter(order -> query.createdAfter() == null || !order.createdAt().isBefore(query.createdAfter()))
                        .filter(order -> query.createdBefore() == null || !order.createdAt().isAfter(query.createdBefore()))
                        .filter(order -> query.updatedAfter() == null || !order.updatedAt().isBefore(query.updatedAfter()))
                        .filter(order -> query.updatedBefore() == null || !order.updatedAt().isAfter(query.updatedBefore()))
                        .filter(order -> query.status() == null || order.status() == query.status())
                        // newest first, as every platform that can sort
                        .sorted(Comparator.comparing(Order::createdAt).reversed())
                        .toList();
                return page(matching, query.pageSize(), offset);
            });
        }

        @Override
        public Mono<Order> cancel(String orderId, CancelOrder request) {
            return call(Capability.ORDER_CANCEL, () -> {
                ignoreForeign(request.scope());
                send();
                Instant now = tick();
                Order current = found(orders.get(orderId), "order " + orderId);
                // The payment is refunded only when the request asks for it
                Order cancelled = current.toBuilder().status(OrderStatus.CANCELLED)
                        .paymentStatus(Boolean.TRUE.equals(request.refund()) ? PaymentStatus.REFUNDED : current.paymentStatus())
                        .cancelledAt(now).updatedAt(now).build();
                orders.put(orderId, cancelled);
                return cancelled;
            });
        }
    }

    private final class Fulfillments implements FulfillmentOperations {

        @Override
        public Flux<Fulfillment> list(String orderId) {
            return callMany(Capability.FULFILLMENT_LIST, () -> {
                send();
                found(orders.get(orderId), "order " + orderId);
                return fulfillments.values().stream().filter(fulfillment -> fulfillment.orderId().equals(orderId)).toList();
            });
        }

        @Override
        public Mono<Fulfillment> create(String orderId, CreateFulfillment request) {
            return call(Capability.FULFILLMENT_CREATE, () -> {
                Optional<FakeFulfillmentExtension> extension =
                        request.extensions().select(store.platform(), FakeFulfillmentExtension.class, ignored);
                ignoreForeign(request.scope());
                String carrierCode = extension.map(FakeFulfillmentExtension::carrierCode).orElse(null);
                if (restricted && carrierCode == null) {
                    throw invalid(Extensions.fieldName(FakeFulfillmentExtension.class, "carrierCode"), "is required on create");
                }
                send();
                Order order = found(orders.get(orderId), "order " + orderId);
                Instant now = tick();
                Fulfillment created = Fulfillment.builder().store(store).id("fulfillment-" + ++sequence).orderId(orderId)
                        .status(FulfillmentStatus.FULFILLED).trackingNumber(request.trackingNumber())
                        .trackingCompany(request.trackingCompany()).trackingUrl(request.trackingUrl())
                        .lines(request.lines()).createdAt(now)
                        .extension(new FakeFulfillmentExtension(store.platform(), carrierCode)).build();
                fulfillments.put(created.id(), created);
                orders.put(orderId, order.toBuilder().fulfillmentStatus(FulfillmentStatus.FULFILLED).updatedAt(now).build());
                return created;
            });
        }

        @Override
        public Mono<Fulfillment> updateTracking(String orderId, String fulfillmentId, UpdateTracking request) {
            return call(Capability.FULFILLMENT_UPDATE_TRACKING, () -> {
                ignoreForeign(request.extensions());
                ignoreForeign(request.scope());
                send();
                Fulfillment current = fulfillments.get(fulfillmentId);
                if (current == null || !current.orderId().equals(orderId)) {
                    throw FakeErrors.notFound(store, "fulfillment " + fulfillmentId + " of order " + orderId);
                }
                Fulfillment.Builder changed = current.toBuilder();
                if (request.trackingNumber() != null) {
                    changed.trackingNumber(request.trackingNumber());
                }
                if (request.trackingCompany() != null) {
                    changed.trackingCompany(request.trackingCompany());
                }
                if (request.trackingUrl() != null) {
                    changed.trackingUrl(request.trackingUrl());
                }
                Fulfillment updated = changed.build();
                fulfillments.put(fulfillmentId, updated);
                return updated;
            });
        }
    }

    private final class Customers implements CustomerOperations {

        @Override
        public Mono<Customer> get(String customerId) {
            return call(Capability.CUSTOMER_GET, () -> {
                send();
                return customers.get(customerId);
            });
        }

        @Override
        public Mono<Page<Customer>> list(CustomerQuery query) {
            return call(Capability.CUSTOMER_LIST, () -> {
                ignoreForeign(query.scope());
                long offset = offset(query.cursor());
                send();
                return page(List.copyOf(customers.values()), query.pageSize(), offset);
            });
        }

        @Override
        public Mono<Customer> create(CreateCustomer request) {
            return call(Capability.CUSTOMER_CREATE, () -> {
                ignoreForeign(request.extensions());
                ignoreForeign(request.scope());
                if (request.email() == null || request.email().isBlank()) {
                    throw invalid("email", "is required");
                }
                send();
                Instant now = tick();
                Customer created = Customer.builder().store(store).id("customer-" + ++sequence).email(request.email())
                        .phone(request.phone()).firstName(request.firstName()).lastName(request.lastName())
                        .fullName(fullName(request.fullName(), request.firstName(), request.lastName()))
                        .defaultAddress(request.defaultAddress()).createdAt(now).updatedAt(now).build();
                customers.put(created.id(), created);
                return created;
            });
        }

        @Override
        public Mono<Customer> update(String customerId, UpdateCustomer request) {
            return call(Capability.CUSTOMER_UPDATE, () -> {
                ignoreForeign(request.extensions());
                ignoreForeign(request.scope());
                send();
                Customer current = found(customers.get(customerId), "customer " + customerId);
                Customer.Builder changed = current.toBuilder().updatedAt(tick());
                if (request.email() != null) {
                    changed.email(request.email());
                }
                if (request.phone() != null) {
                    changed.phone(request.phone());
                }
                if (request.firstName() != null) {
                    changed.firstName(request.firstName());
                }
                if (request.lastName() != null) {
                    changed.lastName(request.lastName());
                }
                if (request.fullName() != null) {
                    changed.fullName(request.fullName());
                }
                if (request.defaultAddress() != null) {
                    changed.defaultAddress(request.defaultAddress());
                }
                Customer updated = changed.build();
                customers.put(customerId, updated);
                return updated;
            });
        }

        @Override
        public Mono<Void> delete(String customerId) {
            return FakeCommerceClient.this.<Void>call(Capability.CUSTOMER_DELETE, () -> {
                send();
                found(customers.remove(customerId), "customer " + customerId);
                return null;
            });
        }

        private String fullName(String fullName, String firstName, String lastName) {
            if (fullName != null || (firstName == null && lastName == null)) {
                return fullName;
            }
            return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
        }
    }

    private final class Webhooks implements WebhookSubscriptionOperations {

        @Override
        public Flux<WebhookSubscription> list() {
            return callMany(Capability.WEBHOOK_LIST, () -> {
                send();
                return List.copyOf(subscriptions.values());
            });
        }

        @Override
        public Mono<WebhookSubscription> subscribe(WebhookTopic topic, URI address) {
            return call(Capability.WEBHOOK_SUBSCRIBE, () -> {
                if (topic == null || topic == WebhookTopic.UNKNOWN) {
                    throw invalid("topic", "must be a unified topic");
                }
                if (address == null) {
                    throw invalid("address", "is required");
                }
                send();
                WebhookSubscription created = new WebhookSubscription("subscription-" + ++sequence, topic,
                        topic.name().toLowerCase(Locale.ROOT), address);
                subscriptions.put(created.id(), created);
                return created;
            });
        }

        @Override
        public Mono<Void> unsubscribe(String subscriptionId) {
            return FakeCommerceClient.this.<Void>call(Capability.WEBHOOK_UNSUBSCRIBE, () -> {
                send();
                found(subscriptions.remove(subscriptionId), "subscription " + subscriptionId);
                return null;
            });
        }
    }
}
