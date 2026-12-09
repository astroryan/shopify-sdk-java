package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderLine;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetOrdersResponseOrdersItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetOrdersResponseOrdersItemLineItemsItem;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetOrdersResponseOrdersItemShippingAddress;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalOrder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * SHOPLINE global's order as the unified one. "Get orders" and "cancel order" return two generated classes;
 * both are read through the item of "get orders", to which the other is converted.
 */
final class ShoplineGlobalOrderMapper {

    private ShoplineGlobalOrderMapper() {
    }

    /** @param order the order of "get orders" or of "cancel order" */
    static Order order(ShoplineGlobalContext context, Object order) {
        GetOrdersResponseOrdersItem item = context.mapper.convertValue(order, GetOrdersResponseOrdersItem.class);
        String currency = item.getCurrency();
        List<OrderLine> lines = new ArrayList<>();
        if (item.getLineItems() != null) {
            item.getLineItems().forEach(line -> lines.add(line(line, currency)));
        }
        var shipping = item.getTotalShippingPriceSet() == null ? null : item.getTotalShippingPriceSet().getShopMoney();
        var company = item.getCompany();
        return Order.builder()
            .store(context.store)
            .id(item.getId())
            .number(item.getName())
            // The order of "cancel order" has no status field; that it carries the time of cancelling says it
            .status(item.getStatus() == null && ShoplineGlobalValues.text(item.getCancelledAt()) != null
                ? OrderStatus.CANCELLED : ShoplineGlobalStatuses.order(item.getStatus()))
            .paymentStatus(ShoplineGlobalStatuses.payment(item.getFinancialStatus()))
            .fulfillmentStatus(ShoplineGlobalStatuses.orderFulfillment(item.getFulfillmentStatus()))
            .currency(currency)
            .subtotal(ShoplineGlobalValues.money(item.getSubtotalPrice(), currency))
            // The order has no total_shipping_price; the amount in the store's currency is in the price set
            .shippingTotal(shipping == null ? null : ShoplineGlobalValues.money(shipping.getAmount(),
                ShoplineGlobalValues.text(shipping.getCurrencyCode()) == null ? currency : shipping.getCurrencyCode()))
            .taxTotal(ShoplineGlobalValues.money(item.getTotalTax(), currency))
            // Nor has it total_price: "current_total_price" is "the total order amount, in the store currency"
            .total(ShoplineGlobalValues.money(item.getCurrentTotalPrice(), currency))
            .customerId(item.getCustomer() == null ? null : ShoplineGlobalValues.text(item.getCustomer().getId()))
            .email(ShoplineGlobalValues.text(item.getEmail()))
            .lines(lines)
            .shippingAddress(address(item.getShippingAddress()))
            .createdAt(ShoplineGlobalValues.instant(item.getCreatedAt()))
            .updatedAt(ShoplineGlobalValues.instant(item.getUpdatedAt()))
            .cancelledAt(ShoplineGlobalValues.instant(item.getCancelledAt()))
            .extension(new ShoplineGlobalOrder(ShoplineGlobalValues.text(item.getNote()),
                ShoplineGlobalValues.text(item.getBuyerNote()), ShoplineGlobalValues.text(item.getPoNumber()),
                company == null ? null : ShoplineGlobalValues.text(company.getId()),
                company == null ? null : ShoplineGlobalValues.text(company.getLocationId()),
                item.getStatus(), item.getFinancialStatus(), item.getFulfillmentStatus()))
            .build();
    }

    private static OrderLine line(GetOrdersResponseOrdersItemLineItemsItem line, String currency) {
        Money unitPrice = ShoplineGlobalValues.money(line.getPrice(), currency);
        return OrderLine.builder()
            .id(line.getId())
            .productId(ShoplineGlobalValues.text(line.getProductId()))
            .variantId(ShoplineGlobalValues.text(line.getVariantId()))
            .sku(ShoplineGlobalValues.text(line.getSku()))
            .title(line.getTitle())
            .quantity(line.getQuantity())
            .unitPrice(unitPrice)
            .total(lineTotal(line, unitPrice))
            .build();
    }

    /**
     * A line has no total of its own: it is the unit price times the quantity, less the discounts allocated to
     * the line ({@code discount_allocations[].amount}), which the same response carries.
     */
    static Money lineTotal(GetOrdersResponseOrdersItemLineItemsItem line, Money unitPrice) {
        if (unitPrice == null || line.getQuantity() == null) {
            return null;
        }
        BigDecimal total = unitPrice.amount().multiply(BigDecimal.valueOf(line.getQuantity()));
        if (line.getDiscountAllocations() != null) {
            for (var discount : line.getDiscountAllocations()) {
                if (ShoplineGlobalValues.text(discount.getAmount()) != null) {
                    total = total.subtract(new BigDecimal(discount.getAmount()));
                }
            }
        }
        return new Money(total, unitPrice.currency());
    }

    private static Address address(GetOrdersResponseOrdersItemShippingAddress address) {
        if (address == null) {
            return null;
        }
        String name = ShoplineGlobalValues.text(address.getName());
        if (name == null) {
            name = ShoplineGlobalCustomerMapper.fullName(address.getFirstName(), address.getLastName());
        }
        return new Address(name, ShoplineGlobalValues.text(address.getCompany()), ShoplineGlobalValues.text(address.getAddress1()),
            ShoplineGlobalValues.text(address.getAddress2()), ShoplineGlobalValues.text(address.getCity()),
            ShoplineGlobalValues.text(address.getProvince()), ShoplineGlobalValues.text(address.getZip()),
            ShoplineGlobalValues.text(address.getCountryCode()), ShoplineGlobalValues.text(address.getPhone()));
    }
}
