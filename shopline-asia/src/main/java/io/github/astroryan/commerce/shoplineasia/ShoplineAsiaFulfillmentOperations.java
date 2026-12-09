package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.FulfillmentOperations;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaFulfillment;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.UpdateOrderDeliveryStatusRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.UpdateOrderRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Order;
import io.github.astroryan.commerce.shoplineasia.openapi.model.OrderDeliveryStatus;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateOrderBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateOrderDeliveryStatusBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateOrderDeliveryStatusResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Fulfillments of a SHOPLINE Asia order. The platform has no fulfillment object: an order has one
 * delivery, with one status and one tracking number. The unified fulfillment is that delivery once
 * it has left the status {@code pending}, and its ID is the order's ID.
 *
 * <p>Orders of a carrier the platform is integrated with are shipped with the native
 * {@code executeShipment}, which books the shipment and returns the tracking number; the unified
 * {@code create} only marks the delivery as shipped.
 */
final class ShoplineAsiaFulfillmentOperations implements FulfillmentOperations {

    private static final String SHIPPED = "shipped";

    private final ShoplineAsiaSupport support;
    private final ShoplineAsiaOrderMapper mapper;
    private final ShoplineAsiaOrderOperations orders;

    ShoplineAsiaFulfillmentOperations(ShoplineAsiaSupport support, ShoplineAsiaOrderMapper mapper,
                                      ShoplineAsiaOrderOperations orders) {
        this.support = support;
        this.mapper = mapper;
        this.orders = orders;
    }

    /** Read from the order: none while the delivery is {@code pending}, one after that. */
    @Override
    public Flux<Fulfillment> list(String orderId) {
        return support.callMany(Capability.FULFILLMENT_LIST, () -> support.facts().flatMapMany(facts ->
            orders.read(orderId)
                .filter(order -> order.getOrderDelivery() != null
                    && ShoplineAsiaStatuses.shipped(ShoplineAsiaSupport.raw(order.getOrderDelivery().getStatus())))
                .map(order -> mapper.fulfillment(order, facts.defaultLanguage()))));
    }

    /**
     * Sets the delivery status of the order to {@code shipped}. The whole order is shipped: a
     * request with lines is refused as a validation error on {@code lines}. The customer gets a
     * mail only with {@code notifyCustomer = true}.
     *
     * <p><b>Two writes when the request has tracking data</b>, because the status request takes
     * none: first Update Order with the tracking number, URL and carrier name, then the status.
     * When the second fails, the order keeps the tracking data and is not marked as shipped;
     * calling {@code create} again repeats both. Neither write is sent again after a server
     * error. Without tracking data it is one request.
     */
    @Override
    public Mono<Fulfillment> create(String orderId, CreateFulfillment request) {
        return support.call(Capability.FULFILLMENT_CREATE, () -> {
            if (!request.lines().isEmpty()) {
                throw support.invalid("lines", "cannot be selected: a SHOPLINE Asia order has one delivery, which is "
                    + "shipped as a whole");
            }
            request.extensions().select(Platform.SHOPLINE_ASIA, ShoplineAsiaFulfillment.class, support.ignored);
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            Mono<UpdateOrderDeliveryStatusResponse> ship = Mono.defer(() -> support.api.orders().updateOrderDeliveryStatus(
                UpdateOrderDeliveryStatusRequest.builder().id(orderId)
                    .body(UpdateOrderDeliveryStatusBody.builder().status(OrderDeliveryStatus.fromValue(SHIPPED))
                        // always sent: "not asked for" is a "no", not the platform's default
                        .mailNotify(Boolean.TRUE.equals(request.notifyCustomer())).build())
                    .build()));
            if (request.trackingNumber() == null && request.trackingCompany() == null && request.trackingUrl() == null) {
                return ship.map(answer -> Fulfillment.builder().store(support.store).id(orderId).orderId(orderId)
                    .status(ShoplineAsiaStatuses.fulfillment(ShoplineAsiaSupport.raw(answer.getStatus())))
                    .createdAt(ShoplineAsiaSupport.instant(answer.getUpdatedAt()))
                    .extension(new ShoplineAsiaFulfillment(ShoplineAsiaSupport.raw(answer.getStatus()), null, null, null))
                    .build());
            }
            return support.facts().flatMap(facts ->
                writeTracking(orderId, request.trackingNumber(), request.trackingCompany(), request.trackingUrl(), facts)
                    .flatMap(order -> ship.map(answer -> mapper.fulfillment(order, facts.defaultLanguage(),
                        ShoplineAsiaSupport.raw(answer.getStatus()), ShoplineAsiaSupport.instant(answer.getUpdatedAt())))));
        });
    }

    /** One request, Update Order, which sends the customer no notification: {@code notifyCustomer = true} is refused. */
    @Override
    public Mono<Fulfillment> updateTracking(String orderId, String fulfillmentId, UpdateTracking request) {
        return support.call(Capability.FULFILLMENT_UPDATE_TRACKING, () -> {
            request.extensions().select(Platform.SHOPLINE_ASIA, ShoplineAsiaFulfillment.class, support.ignored);
            request.scope().reportIgnored(Platform.SHOPLINE_ASIA, support.ignored);
            if (Boolean.TRUE.equals(request.notifyCustomer())) {
                throw support.invalid("notifyCustomer", "SHOPLINE Asia sends no notification when tracking data changes");
            }
            if (orderId == null || !orderId.equals(fulfillmentId)) {
                throw support.notFound("fulfillment " + fulfillmentId + " of order " + orderId
                    + " (the fulfillment of a SHOPLINE Asia order has the order's ID)");
            }
            return support.facts().flatMap(facts ->
                writeTracking(orderId, request.trackingNumber(), request.trackingCompany(), request.trackingUrl(), facts)
                    .map(order -> mapper.fulfillment(order, facts.defaultLanguage())));
        });
    }

    /** The carrier name is a translation object: the unified name is written in the store's default language. */
    private Mono<Order> writeTracking(String orderId, String number, String company, String url, ShoplineAsiaStoreFacts facts) {
        UpdateOrderBody body = UpdateOrderBody.builder().trackingNumber(number).trackingUrl(url)
            .deliveryProviderName(support.translatable("trackingCompany", facts.defaultLanguage(), company, null))
            .build();
        return support.api.orders().updateOrder(UpdateOrderRequest.builder().id(orderId).body(body).build());
    }
}
