package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.FulfillmentOperations;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentOrder;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentOrderLineItem;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentOrderLineItemInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentOrderLineItemsInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentOrderStatus;
import io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentTrackingInput;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Fulfillments.
 *
 * <p>{@code create} is two requests, as Shopify fulfils fulfillment orders and not order lines: the
 * order's fulfillment orders are read, then {@code fulfillmentCreate} is sent for the open ones, or
 * for the ones that hold the requested lines. Nothing is written when the read fails. What is
 * fulfilled must be at one location.
 *
 * <p>{@code updateTracking} replaces the tracking information as a whole on Shopify, so when a field
 * of the request is not set, the fulfillment is read first and the missing fields are taken from it.
 *
 * <p>Neither write carries an idempotency key, so neither is sent again after an HTTP 5xx;
 * {@code list} shows whether the fulfillment was created.
 */
final class ShopifyFulfillmentOperations implements FulfillmentOperations {

    /** The states in which a fulfillment order can still be fulfilled. */
    private static final Set<FulfillmentOrderStatus> FULFILLABLE = Set.of(FulfillmentOrderStatus.OPEN, FulfillmentOrderStatus.IN_PROGRESS);

    private final ShopifyCommerceClient client;

    ShopifyFulfillmentOperations(ShopifyCommerceClient client) {
        this.client = client;
    }

    @Override
    public Flux<Fulfillment> list(String orderId) {
        return client.callMany(Capability.FULFILLMENT_LIST, () -> client.required(client.execute(
                AdminQueries.order(orderId).select(order -> order.id().fulfillments(
                    arguments -> arguments.first(ShopifyPageLimits.FULFILLMENTS), ShopifyMapping::fulfillment))),
                "order " + orderId)
            .flatMapIterable(order -> order.fulfillments().stream()
                .map(fulfillment -> ShopifyMapping.fulfillment(client.store(), fulfillment)).toList()));
    }

    @Override
    public Mono<Fulfillment> create(String orderId, CreateFulfillment request) {
        return client.call(Capability.FULFILLMENT_CREATE, () -> {
            client.ignoreForeign(request.extensions());
            client.ignoreForeign(request.scope());
            for (FulfillmentLine line : request.lines()) {
                if (line.orderLineId() == null || (line.quantity() != null && line.quantity() <= 0)) {
                    throw client.invalid("lines", "need the ID of an order line and, when given, a quantity above 0");
                }
            }
            return client.required(client.execute(AdminQueries.order(orderId).select(order -> order.id().fulfillmentOrders(
                    ShopifyPageLimits.FULFILLMENT_ORDERS, fulfillmentOrder -> fulfillmentOrder.id().status()
                        .assignedLocation(assigned -> assigned.location(location -> location.id()))
                        .lineItems(ShopifyPageLimits.FULFILLMENT_ORDER_LINES, line -> line.id().remainingQuantity()
                            .lineItem(item -> item.id()))))), "order " + orderId)
                .flatMap(order -> {
                    FulfillmentInput.Builder input = FulfillmentInput.builder()
                        .lineItemsByFulfillmentOrder(allocate(order.fulfillmentOrders().nodes(),
                            order.fulfillmentOrders().nextCursor() != null, request.lines()))
                        // always sent: "not asked for" is a "no", not Shopify's default
                        .notifyCustomer(Boolean.TRUE.equals(request.notifyCustomer()));
                    if (request.trackingNumber() != null || request.trackingCompany() != null || request.trackingUrl() != null) {
                        input.trackingInfo(FulfillmentTrackingInput.builder().number(request.trackingNumber())
                            .company(request.trackingCompany()).url(request.trackingUrl()).build());
                    }
                    return client.execute(AdminMutations.fulfillmentCreate(input.build())
                        .select(payload -> payload.fulfillment(ShopifyMapping::fulfillment)));
                })
                .flatMap(payload -> Mono.justOrEmpty(payload.fulfillment()))
                .map(fulfillment -> ShopifyMapping.fulfillment(client.store(), fulfillment));
        });
    }

    /**
     * Which fulfillment orders, and which of their lines, the request fulfils.
     *
     * @param lines empty for everything that is not shipped yet
     */
    private List<FulfillmentOrderLineItemsInput> allocate(List<FulfillmentOrder> fulfillmentOrders, boolean more,
                                                          List<FulfillmentLine> lines) {
        if (more) {
            throw client.invalid("lines", "cannot be resolved: the order has more than " + ShopifyPageLimits.FULFILLMENT_ORDERS
                + " fulfillment orders; fulfil it with ShopifyAdminClient");
        }
        Map<String, List<FulfillmentOrderLineItemInput>> chosen = new LinkedHashMap<>();
        Set<String> locations = new LinkedHashSet<>();
        Map<String, Integer> wanted = new LinkedHashMap<>();
        lines.forEach(line -> wanted.merge(line.orderLineId(), line.quantity() == null ? Integer.MAX_VALUE : line.quantity(),
            (a, b) -> a == Integer.MAX_VALUE || b == Integer.MAX_VALUE ? Integer.MAX_VALUE : a + b));
        for (FulfillmentOrder fulfillmentOrder : fulfillmentOrders) {
            if (!FULFILLABLE.contains(fulfillmentOrder.status())) {
                continue;
            }
            if (fulfillmentOrder.lineItems().nextCursor() != null) {
                throw client.invalid("lines", "cannot be resolved: a fulfillment order has more than "
                    + ShopifyPageLimits.FULFILLMENT_ORDER_LINES + " lines; fulfil it with ShopifyAdminClient");
            }
            List<FulfillmentOrderLineItemInput> items = new ArrayList<>();
            boolean open = false;
            for (FulfillmentOrderLineItem line : fulfillmentOrder.lineItems().nodes()) {
                int remaining = line.remainingQuantity() == null ? 0 : line.remainingQuantity();
                open |= remaining > 0;
                String orderLine = line.lineItem() != null ? line.lineItem().id() : null;
                Integer want = wanted.get(orderLine);
                if (want != null && want > 0 && remaining > 0) {
                    int quantity = Math.min(want, remaining);
                    items.add(FulfillmentOrderLineItemInput.builder().id(line.id()).quantity(quantity).build());
                    wanted.put(orderLine, want == Integer.MAX_VALUE ? want : want - quantity);
                }
            }
            if (lines.isEmpty() ? open : !items.isEmpty()) {
                // without lines the whole fulfillment order is fulfilled, which Shopify takes as "no line list"
                chosen.put(fulfillmentOrder.id(), lines.isEmpty() ? null : items);
                var location = fulfillmentOrder.assignedLocation() != null ? fulfillmentOrder.assignedLocation().location() : null;
                locations.add(location != null ? location.id() : null);
            }
        }
        wanted.forEach((orderLine, left) -> {
            if (left > 0 && (left != Integer.MAX_VALUE || chosen.isEmpty())) {
                throw client.invalid("lines", "name order line " + orderLine + ", of which not that much is left to fulfil");
            }
        });
        if (chosen.isEmpty()) {
            throw client.invalid("lines", "are empty and nothing of the order is left to fulfil");
        }
        if (locations.size() > 1) {
            throw client.invalid("lines", "are at " + locations.size() + " locations: Shopify fulfils one location at a "
                + "time; name the lines of one location, or use ShopifyAdminClient");
        }
        return chosen.entrySet().stream().map(entry -> FulfillmentOrderLineItemsInput.builder()
            .fulfillmentOrderId(entry.getKey()).fulfillmentOrderLineItems(entry.getValue()).build()).toList();
    }

    @Override
    public Mono<Fulfillment> updateTracking(String orderId, String fulfillmentId, UpdateTracking request) {
        return client.call(Capability.FULFILLMENT_UPDATE_TRACKING, () -> {
            client.ignoreForeign(request.extensions());
            client.ignoreForeign(request.scope());
            boolean complete = request.trackingNumber() != null && request.trackingCompany() != null && request.trackingUrl() != null;
            Mono<FulfillmentTrackingInput> tracking = complete
                ? Mono.just(tracking(request.trackingNumber(), request.trackingCompany(), request.trackingUrl()))
                : client.required(client.execute(AdminQueries.fulfillment(fulfillmentId).select(ShopifyMapping::fulfillment)),
                        "fulfillment " + fulfillmentId)
                    .map(current -> ShopifyMapping.fulfillment(client.store(), current))
                    .map(current -> tracking(
                        request.trackingNumber() != null ? request.trackingNumber() : current.trackingNumber(),
                        request.trackingCompany() != null ? request.trackingCompany() : current.trackingCompany(),
                        request.trackingUrl() != null ? request.trackingUrl() : current.trackingUrl()));
            return tracking.flatMap(input -> {
                AdminMutations.FulfillmentTrackingInfoUpdateMutation update = AdminMutations
                    .fulfillmentTrackingInfoUpdate(fulfillmentId, input)
                    .select(payload -> payload.fulfillment(ShopifyMapping::fulfillment))
                    .notifyCustomer(Boolean.TRUE.equals(request.notifyCustomer()));
                return client.execute(update);
            }).flatMap(payload -> Mono.justOrEmpty(payload.fulfillment()))
                .map(fulfillment -> ShopifyMapping.fulfillment(client.store(), fulfillment))
                .as(updated -> client.required(updated, "fulfillment " + fulfillmentId));
        });
    }

    private static FulfillmentTrackingInput tracking(String number, String company, String url) {
        return FulfillmentTrackingInput.builder().number(number).company(company).url(url).build();
    }
}
