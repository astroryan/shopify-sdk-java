package io.github.astroryan.commerce.cafe24;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Customer;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Fulfillment;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Inventory;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Order;
import io.github.astroryan.commerce.cafe24.ext.Cafe24OrderLine;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Product;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Variant;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderLine;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.model.Variant;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Cafe24 resources, as {@link Cafe24Views}, to the unified model of one mall. Sends nothing. */
final class Cafe24Mapping {

    private static final DateTimeFormatter PLAIN = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final StoreRef store;
    private final ObjectMapper mapper;

    Cafe24Mapping(StoreRef store, ObjectMapper mapper) {
        this.store = store;
        this.mapper = mapper;
    }

    /** A generated response object, or what {@code embed} returned, as a view. */
    <T> T view(Object source, Class<T> view) {
        return source == null ? null : mapper.convertValue(source, view);
    }

    /** What {@code embed} returned as a list of views: a list, one object, or nothing. */
    <T> List<T> views(Object embedded, Class<T> view) {
        List<T> views = new ArrayList<>();
        if (embedded instanceof List<?> list) {
            list.forEach(element -> views.add(view(element, view)));
        } else if (embedded instanceof Map<?, ?>) {
            views.add(view(embedded, view));
        }
        return views;
    }

    // --- products ---

    Product product(Cafe24Views.Product source, String currency) {
        List<Variant> variants = views(source.variants(), Cafe24Views.Variant.class).stream()
            .map(variant -> variant(source.productNo(), source.price(), variant, currency)).toList();
        return Product.builder().store(store).id(source.productNo()).title(source.productName())
            .descriptionHtml(source.description()).status(status(source.display(), source.selling()))
            .tags(strings(source.productTag())).options(options(variants)).variants(variants)
            .images(source.detailImage() == null || source.detailImage().isBlank() ? List.of()
                : List.of(new Image(source.detailImage(), null)))
            .createdAt(instant(source.createdDate())).updatedAt(instant(source.updatedDate()))
            .extension(new Cafe24Product(source.supplyPrice(), source.display(), source.selling(), source.retailPrice(),
                source.taxType(), source.taxRate(), source.customProductCode(), source.brandCode(),
                source.manufacturerCode(), source.supplierCode(), categoryNos(source.category()), source.hscode(),
                source.productCondition(), source.engProductName(), source.productCode(), source.shopNo(),
                source.soldOut(), source.approveStatus()))
            .build();
    }

    /** Shown and on sale is ACTIVE; anything else is DRAFT. Cafe24 has no archive. */
    static ProductStatus status(String display, String selling) {
        if (display == null || selling == null) {
            return ProductStatus.UNKNOWN;
        }
        return "T".equals(display) && "T".equals(selling) ? ProductStatus.ACTIVE : ProductStatus.DRAFT;
    }

    /** The price of a variant is the product's price plus the variant's additional amount. */
    Variant variant(String productNo, BigDecimal productPrice, Cafe24Views.Variant source, String currency) {
        Cafe24Views.Inventory stock = source.inventories();
        BigDecimal quantity = source.quantity() != null || stock == null ? source.quantity() : stock.quantity();
        BigDecimal additional = source.additionalAmount() == null ? BigDecimal.ZERO : source.additionalAmount();
        return Variant.builder().store(store).id(source.variantCode()).productId(productNo)
            .sku(blankToNull(source.customVariantCode()))
            .price(productPrice == null ? null : new Money(productPrice.add(additional), currency))
            .optionValues(source.options() == null ? List.of()
                : source.options().stream().map(option -> new OptionValue(option.name(), option.value())).toList())
            .inventoryQuantity(quantity == null ? null : quantity.intValue())
            .extension(new Cafe24Variant(source.additionalAmount(),
                source.useInventory() != null || stock == null ? source.useInventory() : stock.useInventory(),
                source.display(), source.selling()))
            .build();
    }

    /** The options of a product are the names and values its variants use, in their order. */
    private static List<ProductOption> options(List<Variant> variants) {
        Map<String, Set<String>> values = new LinkedHashMap<>();
        for (Variant variant : variants) {
            for (OptionValue option : variant.optionValues()) {
                values.computeIfAbsent(option.name(), name -> new LinkedHashSet<>()).add(option.value());
            }
        }
        return values.entrySet().stream().map(option -> new ProductOption(option.getKey(), List.copyOf(option.getValue())))
            .toList();
    }

    private List<Integer> categoryNos(Object category) {
        List<Integer> numbers = views(category, Cafe24Views.Category.class).stream().map(Cafe24Views.Category::categoryNo)
            .toList();
        return numbers.isEmpty() ? null : numbers;
    }

    InventoryLevel level(String productNo, String variantCode, Cafe24Views.Inventory source) {
        return new InventoryLevel(productNo, variantCode, null, source.quantity() == null ? null : source.quantity().intValue(),
            source.useInventory() == null ? null : "T".equals(source.useInventory()),
            Extensions.of(List.of(new Cafe24Inventory(
                source.safetyInventory() == null ? null : source.safetyInventory().intValue(),
                source.inventoryControlType(), source.displaySoldout()))));
    }

    // --- orders ---

    Order order(Cafe24Views.Order source) {
        String currency = source.currency();
        List<Cafe24Views.OrderItem> items = views(source.items(), Cafe24Views.OrderItem.class);
        List<Cafe24Views.Buyer> buyer = views(source.buyer(), Cafe24Views.Buyer.class);
        List<Address> receivers = views(source.receivers(), Cafe24Views.Receiver.class).stream().map(Cafe24Mapping::address)
            .toList();
        Cafe24Views.Amounts actual = source.actualOrderAmount();
        Cafe24Views.Amounts initial = source.initialOrderAmount();
        String buyerEmail = buyer.isEmpty() ? null : blankToNull(buyer.get(0).email());
        return Order.builder().store(store).id(source.orderId()).number(source.orderId())
            .status(Cafe24OrderStatuses.order(source.canceled())).paymentStatus(Cafe24OrderStatuses.payment(source.paid()))
            .fulfillmentStatus(Cafe24OrderStatuses.fulfillment(items.stream().map(Cafe24Views.OrderItem::orderStatus).toList()))
            .currency(currency)
            .subtotal(actual == null ? null : money(actual.orderPriceAmount(), currency))
            .shippingTotal(actual == null ? null : money(actual.shippingFee(), currency))
            .taxTotal(actual == null ? null : money(actual.tax(), currency))
            .total(actual == null ? null : money(actual.paymentAmount(), currency))
            .customerId(blankToNull(source.memberId()))
            .email(buyerEmail != null ? buyerEmail : blankToNull(source.memberEmail()))
            .lines(items.stream().map(item -> line(item, currency)).toList())
            .shippingAddress(receivers.isEmpty() ? null : receivers.get(0))
            .createdAt(instant(source.orderDate())).cancelledAt(instant(source.cancelDate()))
            .extension(new Cafe24Order(source.orderPlaceId(), source.marketId(), strings(source.paymentMethod()),
                strings(source.paymentGatewayNames()), source.shippingStatus(), source.paid(), source.canceled(),
                initial == null ? null : initial.paymentAmount(), source.shopNo(), receivers))
            .build();
    }

    private OrderLine line(Cafe24Views.OrderItem item, String currency) {
        BigDecimal unit = item.productPrice() == null ? null
            : item.productPrice().add(item.optionPrice() == null ? BigDecimal.ZERO : item.optionPrice());
        return OrderLine.builder().id(item.orderItemCode()).productId(item.productNo()).variantId(item.variantCode())
            .sku(blankToNull(item.customVariantCode())).title(item.productName()).quantity(item.quantity())
            .unitPrice(money(unit, currency)).total(money(item.paymentAmount(), currency))
            .extension(new Cafe24OrderLine(item.orderStatus(), item.statusCode(), blankToNull(item.claimCode()),
                blankToNull(item.shippingCode()), blankToNull(item.trackingNo())))
            .build();
    }

    private static Address address(Cafe24Views.Receiver receiver) {
        return Address.builder().name(receiver.name()).address1(receiver.address1()).address2(receiver.address2())
            .city(receiver.cityEn()).province(receiver.stateEn()).postalCode(receiver.zipcode())
            .countryCode(blankToNull(receiver.countryCode()))
            .phone(blankToNull(receiver.cellphone()) != null ? receiver.cellphone() : receiver.phone()).build();
    }

    /**
     * @param orderId      the order the shipment was read for; the answer to a tracking update names none
     * @param shippingCode likewise
     */
    Fulfillment fulfillment(String orderId, String shippingCode, Cafe24Views.Shipment source) {
        List<String> states = new ArrayList<>();
        List<FulfillmentLine> lines = new ArrayList<>();
        if (source.items() != null) {
            source.items().forEach(item -> {
                states.add(item.status());
                lines.add(new FulfillmentLine(item.orderItemCode(), null));
            });
        } else {
            states.add(source.status());
            if (source.orderItemCode() != null) {
                source.orderItemCode().forEach(code -> lines.add(new FulfillmentLine(code, null)));
            }
        }
        Set<String> distinct = new LinkedHashSet<>(states.stream().map(state -> state == null ? null : state.trim()).toList());
        return Fulfillment.builder().store(store).id(source.shippingCode() != null ? source.shippingCode() : shippingCode)
            .orderId(source.orderId() != null ? source.orderId() : orderId)
            .status(Cafe24OrderStatuses.shipment(states)).trackingNumber(blankToNull(source.trackingNo())).lines(lines)
            .extension(new Cafe24Fulfillment(source.shippingCompanyCode(), source.carrierId(),
                distinct.size() == 1 ? distinct.iterator().next() : null))
            .build();
    }

    // --- customers, store ---

    Customer customer(Cafe24Views.Customer source) {
        boolean noAddress = source.address1() == null && source.zipcode() == null;
        return Customer.builder().store(store).id(source.memberId()).email(blankToNull(source.email()))
            .phone(blankToNull(source.cellphone())).fullName(source.name())
            .defaultAddress(noAddress ? null : Address.builder().name(source.name()).address1(source.address1())
                .address2(source.address2()).city(source.city()).province(source.state()).postalCode(source.zipcode())
                .countryCode(blankToNull(source.countryCode())).phone(blankToNull(source.cellphone())).build())
            .createdAt(instant(source.createdDate()))
            .extension(new Cafe24Customer(source.groupNo(), source.totalPoints(), source.availablePoints(),
                source.availableCredits(), source.memberAuthentication()))
            .build();
    }

    static StoreInfo storeInfo(Cafe24Views.Shop shop) {
        String domain = blankToNull(shop.primaryDomain()) != null ? shop.primaryDomain() : shop.baseDomain();
        return new StoreInfo(shop.shopName(), domain, shop.currencyCode(),
            shop.timezone() == null ? null : ZoneId.of(shop.timezone()),
            shop.languageCode() == null ? null : shop.languageCode().replace('_', '-'));
    }

    // --- scalars ---

    private static Money money(BigDecimal amount, String currency) {
        return amount == null || currency == null ? null : new Money(amount, currency);
    }

    /** A date as Cafe24 writes it: with an offset, or, in a few fields, plain in the zone of the mall's dates. */
    static Instant instant(String date) {
        if (date == null || date.isBlank()) {
            return null;
        }
        try {
            return OffsetDateTime.parse(date).toInstant();
        } catch (DateTimeParseException withoutOffset) {
            try {
                return LocalDateTime.parse(date, PLAIN).atZone(Cafe24OrderWindow.ZONE).toInstant();
            } catch (DateTimeParseException unknown) {
                return null;
            }
        }
    }

    /** A list of texts that Cafe24 sends as an array, as one comma-separated text, or not at all. */
    private static List<String> strings(Object value) {
        if (value instanceof List<?> list) {
            return list.stream().filter(element -> element != null).map(Object::toString).toList();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Arrays.stream(text.split(",")).map(String::trim).toList();
        }
        return List.of();
    }

    static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text;
    }
}
