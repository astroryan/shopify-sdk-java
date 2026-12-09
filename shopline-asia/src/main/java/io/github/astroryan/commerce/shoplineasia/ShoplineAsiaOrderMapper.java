package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderLine;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaFulfillment;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaOrder;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaOrderLine;
import io.github.astroryan.commerce.shoplineasia.openapi.model.OrderDelivery;
import io.github.astroryan.commerce.shoplineasia.openapi.model.OrderDeliveryAddress;
import io.github.astroryan.commerce.shoplineasia.openapi.model.OrderDeliveryData;
import io.github.astroryan.commerce.shoplineasia.openapi.model.OrderItem;
import io.github.astroryan.commerce.shoplineasia.openapi.model.OrderPayment;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads a SHOPLINE Asia order into the unified model, and its one delivery into a fulfillment.
 *
 * <ul>
 *   <li>The statuses come from three fields of the order: {@code status}, {@code order_payment.status}
 *       and {@code order_delivery.status}; {@link ShoplineAsiaStatuses} has the tables.</li>
 *   <li>The shipping total is {@code order_delivery.total}, which the reference types as a
 *       translation object; {@code spec/overrides.json} corrects it to an amount.</li>
 *   <li>A line names its variant by {@code item_variation_key}; the line of a product without
 *       variations has none, and its variant is the product itself.</li>
 *   <li>The platform has no time of cancellation: {@code cancelledAt} is null.</li>
 * </ul>
 *
 * Not confirmed with a live store: that the carrier name written with Update Order
 * ({@code delivery_provider_name}) comes back as {@code delivery_data.name_translations}, which is
 * where the tracking number and URL are; and which of the amounts can be null.
 */
final class ShoplineAsiaOrderMapper {

    private final ShoplineAsiaSupport support;

    ShoplineAsiaOrderMapper(ShoplineAsiaSupport support) {
        this.support = support;
    }

    Order order(io.github.astroryan.commerce.shoplineasia.openapi.model.Order order, String language) {
        OrderDelivery delivery = order.getOrderDelivery();
        OrderPayment payment = order.getOrderPayment();
        OrderDeliveryAddress address = order.getDeliveryAddress();
        String rawStatus = ShoplineAsiaSupport.raw(order.getStatus());
        String paymentStatus = payment == null ? null : ShoplineAsiaSupport.raw(payment.getStatus());
        String deliveryStatus = delivery == null ? null : ShoplineAsiaSupport.raw(delivery.getStatus());
        List<OrderLine> lines = new ArrayList<>();
        if (order.getSubtotalItems() != null) {
            order.getSubtotalItems().forEach(item -> lines.add(line(item, language)));
        }
        return Order.builder().store(support.store).id(order.getId())
            .number(order.getOrderNumber())
            .status(ShoplineAsiaStatuses.order(rawStatus))
            .paymentStatus(ShoplineAsiaStatuses.payment(paymentStatus))
            .fulfillmentStatus(ShoplineAsiaStatuses.orderFulfillment(deliveryStatus))
            .currency(order.getCurrencyIso())
            .subtotal(ShoplineAsiaMoney.of(order.getSubtotal()))
            .shippingTotal(delivery == null ? null : ShoplineAsiaMoney.of(delivery.getTotal()))
            .taxTotal(ShoplineAsiaMoney.of(order.getTotalTaxFee()))
            .total(ShoplineAsiaMoney.of(order.getTotal()))
            .customerId(order.getCustomerId())
            .email(order.getCustomerEmail())
            .lines(lines)
            .shippingAddress(address(address))
            .createdAt(ShoplineAsiaSupport.instant(order.getCreatedAt()))
            .updatedAt(ShoplineAsiaSupport.instant(order.getUpdatedAt()))
            .extension(new ShoplineAsiaOrder(rawStatus, paymentStatus, deliveryStatus,
                delivery == null ? null : ShoplineAsiaSupport.raw(delivery.getDeliveryStatus()),
                ShoplineAsiaSupport.raw(order.getCreatedBy()),
                order.getOrderSource() == null ? null : ShoplineAsiaSupport.raw(order.getOrderSource().getType()),
                order.getRefOrderId(), order.getInvoice() == null ? null : order.getInvoice().getInvoiceNumber(),
                order.getParentOrderId(), address == null ? null : address.getDistrict(),
                address == null ? null : address.getLayer1(), address == null ? null : address.getLayer2(),
                address == null ? null : address.getLayer3(), address == null ? null : address.getLogisticCodes()))
            .build();
    }

    /** The delivery of the order as its fulfillment, in the state the order shows. */
    Fulfillment fulfillment(io.github.astroryan.commerce.shoplineasia.openapi.model.Order order, String language) {
        OrderDelivery delivery = order.getOrderDelivery();
        return fulfillment(order, language, delivery == null ? null : ShoplineAsiaSupport.raw(delivery.getStatus()),
            delivery == null ? null : ShoplineAsiaSupport.instant(delivery.getShippedAt()));
    }

    /** The same with the delivery status of a later answer, for an order that was read before it was shipped. */
    Fulfillment fulfillment(io.github.astroryan.commerce.shoplineasia.openapi.model.Order order, String language,
                            String deliveryStatus, Instant shippedAt) {
        OrderDelivery delivery = order.getOrderDelivery();
        OrderDeliveryData data = order.getDeliveryData();
        return Fulfillment.builder().store(support.store).id(order.getId()).orderId(order.getId())
            .status(ShoplineAsiaStatuses.fulfillment(deliveryStatus))
            .trackingNumber(data == null ? null : data.getTrackingNumber())
            .trackingCompany(data == null ? null : support.text(data.getNameTranslations(), language))
            .trackingUrl(data == null ? null : data.getUrl())
            .createdAt(shippedAt)
            .extension(new ShoplineAsiaFulfillment(deliveryStatus,
                delivery == null ? null : ShoplineAsiaSupport.raw(delivery.getDeliveryStatus()),
                delivery == null ? null : delivery.getDeliveryOptionId(),
                delivery == null ? null : delivery.getPlatform()))
            .build();
    }

    private OrderLine line(OrderItem item, String language) {
        String itemType = ShoplineAsiaSupport.raw(item.getItemType());
        String variantId = item.getItemVariationKey() != null && !item.getItemVariationKey().isBlank()
            ? item.getItemVariationKey()
            // A product without variations is its own variant; an addon product or a gift has no variant
            : "Product".equals(itemType) ? item.getItemId() : null;
        return OrderLine.builder().id(item.getId())
            .productId(item.getItemId())
            .variantId(variantId)
            .sku(item.getSku())
            .title(support.text(item.getTitleTranslations(), language))
            .quantity(ShoplineAsiaSupport.whole(item.getQuantity()))
            .unitPrice(ShoplineAsiaMoney.of(item.getItemPrice()))
            .total(ShoplineAsiaMoney.of(item.getTotal()))
            .extension(new ShoplineAsiaOrderLine(itemType, support.translations(item.getTitleTranslations())))
            .build();
    }

    static Address address(OrderDeliveryAddress address) {
        return address == null ? null : Address.builder().name(address.getRecipientName())
            .address1(address.getAddress1()).address2(address.getAddress2()).city(address.getCity())
            .province(address.getState()).postalCode(address.getPostcode()).countryCode(address.getCountryCode())
            .phone(address.getRecipientPhone()).build();
    }
}
