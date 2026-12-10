package io.github.astroryan.commerce.contract.mock;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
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
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.http.RestCall;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.http.RestResponse;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.CustomerQuery;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Location;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.paging.Page;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The smallest adapter over HTTP: a platform that does not exist, with seven operations, called
 * through the core's {@link RestInvoker}. It exists to run contract classes on
 * {@code MockContractBackend}; a real adapter has the same order of steps in every operation:
 * capability, extensions and validation, request, answer.
 */
final class SampleRestClient implements CommerceClient {

    static final int MAX_PAGE_SIZE = 50;

    private static final TypeReference<JsonNode> TREE = new TypeReference<>() { };
    private static final Pattern NEXT_CURSOR = Pattern.compile("[?&]cursor=([^&>]+)[^>]*>; rel=\"next\"");

    private final StoreRef store;
    private final RestInvoker invoker;
    private final BiConsumer<Platform, Class<?>> ignored;
    private final Capabilities capabilities;

    /** @param ignored receives every extension of another platform; an adapter passes its runtime's listeners */
    SampleRestClient(StoreRef store, RestInvoker invoker, BiConsumer<Platform, Class<?>> ignored) {
        this.store = store;
        this.invoker = invoker;
        this.ignored = ignored;
        Capabilities.Builder table = Capabilities.builder();
        for (Capability capability : Capability.values()) {
            table.unsupported(capability, "the sample platform has no such operation");
        }
        this.capabilities = table.supported(Capability.STORE_GET, Capability.PRODUCT_GET, Capability.PRODUCT_LIST,
                Capability.PRODUCT_UPDATE, Capability.PRODUCT_DELETE, Capability.ORDER_GET, Capability.CUSTOMER_GET).build();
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
        if (nativeClientType.isInstance(invoker)) {
            return nativeClientType.cast(invoker);
        }
        throw new IllegalArgumentException("The sample platform has no native client of type "
                + nativeClientType.getName() + "; it has " + RestInvoker.class.getName());
    }

    // --- what every operation goes through ---

    private <T> Mono<T> call(Capability capability, Supplier<Mono<T>> body) {
        return Mono.defer(() -> capabilities.supports(capability) ? body.get() : Mono.error(unsupported(capability)));
    }

    private <T> Flux<T> refuseMany(Capability capability) {
        return Flux.error(() -> unsupported(capability));
    }

    private CommerceException unsupported(Capability capability) {
        return new UnsupportedCapabilityException(store.platform(), capability,
                capability + " is not supported on the sample platform: " + capabilities.describe(capability).note());
    }

    private Mono<RestResponse<JsonNode>> send(RestCall call) {
        return invoker.invoke(call, TREE);
    }

    /** {@code get} of a missing resource is empty; the platform says 404. */
    private Mono<JsonNode> getOrEmpty(String operation, String pathTemplate, String id) {
        return send(RestCall.builder("GET", pathTemplate).operation(operation).pathParam("id", id).build())
                .mapNotNull(RestResponse::body)
                .onErrorResume(CommerceException.class,
                        failure -> failure.kind() == ErrorKind.NOT_FOUND ? Mono.empty() : Mono.error(failure));
    }

    private Product product(JsonNode json) {
        String id = json.path("id").asText();
        Variant variant = Variant.builder().store(store).id(id + "-default").productId(id)
                .price(Money.of(json.path("price").asText("0"), "KRW")).build();
        return Product.builder().store(store).id(id).title(json.path("name").asText()).variants(List.of(variant)).build();
    }

    // --- the domains ---

    @Override
    public StoreOperations storeInfo() {
        return () -> call(Capability.STORE_GET, () -> send(RestCall.builder("GET", "/store").operation("getStore").build())
                .map(response -> {
                    JsonNode json = response.body();
                    return new StoreInfo(json.path("name").asText(), json.path("domain").asText(),
                            json.path("currency").asText(), ZoneId.of(json.path("time_zone").asText()),
                            json.path("locale").asText());
                }));
    }

    @Override
    public ProductOperations products() {
        return new ProductOperations() {
            @Override
            public Mono<Product> get(String productId) {
                return call(Capability.PRODUCT_GET, () -> getOrEmpty("getProduct", "/products/{id}", productId)
                        .map(SampleRestClient.this::product));
            }

            @Override
            public Mono<Page<Product>> list(ProductQuery query) {
                return call(Capability.PRODUCT_LIST, () -> {
                    query.scope().reportIgnored(store.platform(), ignored);
                    Integer limit = query.pageSize() == null ? null : Math.min(query.pageSize(), MAX_PAGE_SIZE);
                    RestCall request = RestCall.builder("GET", "/products").operation("listProducts")
                            .queryParam("limit", limit).queryParam("cursor", query.cursor()).build();
                    return send(request).map(response -> {
                        List<Product> items = new ArrayList<>();
                        response.body().path("products").forEach(json -> items.add(product(json)));
                        // The platform names the next page in a link header, as SHOPLINE global does
                        String link = response.header("Link");
                        Matcher next = link == null ? null : NEXT_CURSOR.matcher(link);
                        return new Page<>(items, next != null && next.find() ? next.group(1) : null);
                    });
                });
            }

            @Override
            public Mono<Product> create(CreateProduct request) {
                return call(Capability.PRODUCT_CREATE, Mono::empty);
            }

            @Override
            public Mono<Product> update(String productId, UpdateProduct request) {
                return call(Capability.PRODUCT_UPDATE, () -> {
                    request.extensions().reportIgnored(store.platform(), ignored);
                    request.scope().reportIgnored(store.platform(), ignored);
                    if (request.handle() != null) {
                        // A value the platform cannot take: a validation error with the field, not "unsupported"
                        return Mono.error(CommerceException.builder(ErrorKind.VALIDATION, "handle: the sample platform has no handle")
                                .store(store).fieldErrors(List.of(new FieldError("handle", "the sample platform has no handle", null)))
                                .build());
                    }
                    // Only the fields that are set, so that the others stay unchanged
                    Map<String, Object> body = new LinkedHashMap<>();
                    if (request.title() != null) {
                        body.put("name", request.title());
                    }
                    return send(RestCall.builder("PUT", "/products/{id}").operation("updateProduct")
                            .pathParam("id", productId).body(body).build())
                            .map(response -> product(response.body()));
                });
            }

            @Override
            public Mono<Void> delete(String productId) {
                return call(Capability.PRODUCT_DELETE, () -> invoker.invoke(
                        RestCall.builder("DELETE", "/products/{id}").operation("deleteProduct").pathParam("id", productId).build(),
                        new TypeReference<Void>() { }).then());
            }
        };
    }

    @Override
    public OrderOperations orders() {
        return new OrderOperations() {
            @Override
            public Mono<Order> get(String orderId) {
                return call(Capability.ORDER_GET, () -> getOrEmpty("getOrder", "/orders/{id}", orderId)
                        .map(json -> Order.builder().store(store).id(json.path("id").asText()).build()));
            }

            @Override
            public Mono<Page<Order>> list(OrderQuery query) {
                return call(Capability.ORDER_LIST, Mono::empty);
            }

            @Override
            public Mono<Order> cancel(String orderId, CancelOrder request) {
                return call(Capability.ORDER_CANCEL, Mono::empty);
            }
        };
    }

    @Override
    public CustomerOperations customers() {
        return new CustomerOperations() {
            @Override
            public Mono<Customer> get(String customerId) {
                return call(Capability.CUSTOMER_GET, () -> getOrEmpty("getCustomer", "/customers/{id}", customerId)
                        .map(json -> Customer.builder().store(store).id(json.path("id").asText()).build()));
            }

            @Override
            public Mono<Page<Customer>> list(CustomerQuery query) {
                return call(Capability.CUSTOMER_LIST, Mono::empty);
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
                return call(Capability.CUSTOMER_DELETE, Mono::empty);
            }
        };
    }

    @Override
    public VariantOperations variants() {
        return new VariantOperations() {
            @Override
            public Flux<Variant> list(String productId) {
                return refuseMany(Capability.VARIANT_LIST);
            }

            @Override
            public Mono<Variant> get(String productId, String variantId) {
                return call(Capability.VARIANT_GET, Mono::empty);
            }

            @Override
            public Mono<Variant> create(String productId, CreateVariant request) {
                return call(Capability.VARIANT_CREATE, Mono::empty);
            }

            @Override
            public Mono<Variant> update(String productId, String variantId, UpdateVariant request) {
                return call(Capability.VARIANT_UPDATE, Mono::empty);
            }

            @Override
            public Mono<Void> delete(String productId, String variantId) {
                return call(Capability.VARIANT_DELETE, Mono::empty);
            }
        };
    }

    @Override
    public InventoryOperations inventory() {
        return new InventoryOperations() {
            @Override
            public Flux<InventoryLevel> get(String productId, String variantId) {
                return refuseMany(Capability.INVENTORY_GET);
            }

            @Override
            public Mono<InventoryLevel> set(String productId, String variantId, SetInventory request) {
                return call(Capability.INVENTORY_SET, Mono::empty);
            }

            @Override
            public Mono<InventoryLevel> adjust(String productId, String variantId, AdjustInventory request) {
                return call(Capability.INVENTORY_ADJUST, Mono::empty);
            }

            @Override
            public Flux<Location> locations() {
                return refuseMany(Capability.LOCATION_LIST);
            }
        };
    }

    @Override
    public FulfillmentOperations fulfillments() {
        return new FulfillmentOperations() {
            @Override
            public Flux<Fulfillment> list(String orderId) {
                return refuseMany(Capability.FULFILLMENT_LIST);
            }

            @Override
            public Mono<Fulfillment> create(String orderId, CreateFulfillment request) {
                return call(Capability.FULFILLMENT_CREATE, Mono::empty);
            }

            @Override
            public Mono<Fulfillment> updateTracking(String orderId, String fulfillmentId, UpdateTracking request) {
                return call(Capability.FULFILLMENT_UPDATE_TRACKING, Mono::empty);
            }
        };
    }

    @Override
    public WebhookSubscriptionOperations webhooks() {
        return new WebhookSubscriptionOperations() {
            @Override
            public Flux<WebhookSubscription> list() {
                return refuseMany(Capability.WEBHOOK_LIST);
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
}
