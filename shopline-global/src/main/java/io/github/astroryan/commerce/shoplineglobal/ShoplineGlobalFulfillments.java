package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.FulfillmentOperations;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ShippingAndFulfillmentApi.CreateAFulfillmentBasedOnAnOrderRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ShippingAndFulfillmentApi.QueryAllFulfillmentsForAnOrderRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ShippingAndFulfillmentApi.UpdateTrackingNumberRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAFulfillmentBasedOnAnOrderBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAFulfillmentBasedOnAnOrderBodyFulfillment;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAFulfillmentBasedOnAnOrderBodyFulfillmentLineItemsItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.CreateAReturnFulfillmentBodyTrackingInfo;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.QueryAllFulfillmentsForAnOrderResponseFulfillmentsItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateTrackingNumberBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.UpdateTrackingNumberBodyFulfillment;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalFulfillment;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;

/**
 * Fulfillments of an order on Admin REST ({@code /orders/{order_id}/fulfillments.json}). Tracking is sent as
 * {@code tracking_info_list} with one entry: the single fields {@code tracking_number}, {@code tracking_company}
 * and {@code tracking_url} are deprecated in requests since {@code v20250601}.
 */
final class ShoplineGlobalFulfillments implements FulfillmentOperations {

    private final ShoplineGlobalContext context;

    ShoplineGlobalFulfillments(ShoplineGlobalContext context) {
        this.context = context;
    }

    @Override
    public Flux<Fulfillment> list(String orderId) {
        return context.flux(Capability.FULFILLMENT_LIST, () -> context.api.shippingAndFulfillment()
            .queryAllFulfillmentsForAnOrder(QueryAllFulfillmentsForAnOrderRequest.builder().orderId(orderId).build())
            .flatMapIterable(response -> response.getFulfillments() == null ? List.of() : response.getFulfillments())
            .map(fulfillment -> fulfillment(fulfillment, orderId)));
    }

    /**
     * One request. Without lines no {@code line_items} are sent, which ships what is left of the order. The
     * ID of an order line must be a whole number here, because SHOPLINE types it so in this body. Not sent
     * again after an HTTP 5xx; list the fulfillments of the order to find out whether it was processed.
     */
    @Override
    public Mono<Fulfillment> create(String orderId, CreateFulfillment request) {
        return context.mono(Capability.FULFILLMENT_CREATE, () -> {
            context.select(request.extensions(), ShoplineGlobalFulfillment.class);
            context.reportIgnored(request.scope());
            CreateAFulfillmentBasedOnAnOrderBodyFulfillment.Builder fulfillment = CreateAFulfillmentBasedOnAnOrderBodyFulfillment.builder()
                // always sent: "not asked for" is a "no", not SHOPLINE's default, which is not documented
                .notifyCustomer(Boolean.TRUE.equals(request.notifyCustomer()))
                .trackingInfoList(tracking(request.trackingNumber(), request.trackingCompany(), request.trackingUrl()));
            if (!request.lines().isEmpty()) {
                List<CreateAFulfillmentBasedOnAnOrderBodyFulfillmentLineItemsItem> lines = new ArrayList<>();
                for (FulfillmentLine line : request.lines()) {
                    lines.add(CreateAFulfillmentBasedOnAnOrderBodyFulfillmentLineItemsItem.builder()
                        .id(lineId(line.orderLineId())).quantity(quantity(line.quantity())).build());
                }
                fulfillment.lineItems(lines);
            }
            return context.api.shippingAndFulfillment().createAFulfillmentBasedOnAnOrder(
                    CreateAFulfillmentBasedOnAnOrderRequest.builder().orderId(orderId)
                        .body(CreateAFulfillmentBasedOnAnOrderBody.builder().fulfillment(fulfillment.build()).build()).build())
                .map(response -> fulfillment(response.getFulfillment(), orderId));
        });
    }

    /**
     * One request that replaces the tracking of the fulfillment. A tracking number is required, and SHOPLINE
     * global cannot notify the customer of the change: {@code notifyCustomer = true} is refused.
     */
    @Override
    public Mono<Fulfillment> updateTracking(String orderId, String fulfillmentId, UpdateTracking request) {
        return context.mono(Capability.FULFILLMENT_UPDATE_TRACKING, () -> {
            context.select(request.extensions(), ShoplineGlobalFulfillment.class);
            context.reportIgnored(request.scope());
            if (Boolean.TRUE.equals(request.notifyCustomer())) {
                throw context.invalid("notifyCustomer", "SHOPLINE global has no notification for a change of tracking");
            }
            if (ShoplineGlobalValues.text(request.trackingNumber()) == null) {
                throw context.invalid("trackingNumber", "is required");
            }
            UpdateTrackingNumberBody body = UpdateTrackingNumberBody.builder().fulfillment(UpdateTrackingNumberBodyFulfillment.builder()
                .trackingInfoList(tracking(request.trackingNumber(), request.trackingCompany(), request.trackingUrl()))
                .build()).build();
            return context.api.shippingAndFulfillment().updateTrackingNumber(UpdateTrackingNumberRequest.builder()
                    .orderId(orderId).fulfillmentId(fulfillmentId).body(body).build())
                .map(response -> fulfillment(response.getFulfillment(), orderId));
        });
    }

    // One entry, or null (not sent) for a fulfillment without tracking
    private List<CreateAReturnFulfillmentBodyTrackingInfo> tracking(String number, String company, String url) {
        if (ShoplineGlobalValues.text(number) == null) {
            if (ShoplineGlobalValues.text(company) != null || ShoplineGlobalValues.text(url) != null) {
                throw context.invalid("trackingNumber", "SHOPLINE global takes a tracking company or URL only with a tracking number");
            }
            return null;
        }
        return List.of(CreateAReturnFulfillmentBodyTrackingInfo.builder().trackingNumber(number).trackingCompany(company)
            .trackingUrl(url).build());
    }

    private Long lineId(String orderLineId) {
        try {
            return Long.valueOf(orderLineId);
        } catch (NumberFormatException e) {
            throw context.invalid("lines.orderLineId", "'" + orderLineId + "' is not the ID of an order line of SHOPLINE global,"
                + " which is a whole number in a fulfillment");
        }
    }

    private Integer quantity(Integer quantity) {
        if (quantity == null) {
            throw context.invalid("lines.quantity", "is required on SHOPLINE global");
        }
        return quantity;
    }

    /**
     * "List", "create" and "update tracking" return three generated classes; all are read through the item
     * of the list, to which the others are converted.
     */
    private Fulfillment fulfillment(Object fulfillment, String orderId) {
        QueryAllFulfillmentsForAnOrderResponseFulfillmentsItem item =
            context.mapper.convertValue(fulfillment, QueryAllFulfillmentsForAnOrderResponseFulfillmentsItem.class);
        String number = item.getTrackingNumber();
        String company = item.getTrackingCompany();
        String url = item.getTrackingUrl();
        if (item.getTrackingInfoList() != null && !item.getTrackingInfoList().isEmpty()) {
            CreateAReturnFulfillmentBodyTrackingInfo first = item.getTrackingInfoList().get(0);
            number = first.getTrackingNumber();
            company = first.getTrackingCompany();
            url = first.getTrackingUrl();
        }
        List<FulfillmentLine> lines = new ArrayList<>();
        if (item.getLineItems() != null) {
            // "fulfillment_quantity" is what this fulfillment ships of the line; "quantity" is what was ordered
            item.getLineItems().forEach(line -> lines.add(new FulfillmentLine(line.getId(),
                line.getFulfillmentQuantity() != null ? line.getFulfillmentQuantity() : line.getQuantity())));
        }
        return Fulfillment.builder()
            .store(context.store)
            .id(item.getId())
            .orderId(ShoplineGlobalValues.text(item.getOrderId()) == null ? orderId : item.getOrderId())
            .status(ShoplineGlobalStatuses.fulfillment(item.getStatus()))
            .trackingNumber(ShoplineGlobalValues.text(number))
            .trackingCompany(ShoplineGlobalValues.text(company))
            .trackingUrl(ShoplineGlobalValues.text(url))
            .lines(lines)
            .createdAt(ShoplineGlobalValues.instant(item.getCreatedAt()))
            .extension(new ShoplineGlobalFulfillment(ShoplineGlobalValues.text(item.getName()), item.getStatus(),
                ShoplineGlobalValues.text(item.getShipmentStatus())))
            .build();
    }
}
