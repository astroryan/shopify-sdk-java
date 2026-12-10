package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.extension.Extensions;
import io.github.astroryan.commerce.graphql.Connection;
import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.Fulfillment;
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.Image;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderLine;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.shopify.admin.v2026_10.LineItem;
import io.github.astroryan.commerce.shopify.admin.v2026_10.MailingAddress;
import io.github.astroryan.commerce.shopify.admin.v2026_10.MediaImage;
import io.github.astroryan.commerce.shopify.admin.v2026_10.MoneyBag;
import io.github.astroryan.commerce.shopify.admin.v2026_10.OrderDisplayFinancialStatus;
import io.github.astroryan.commerce.shopify.admin.v2026_10.OrderDisplayFulfillmentStatus;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductVariant;
import io.github.astroryan.commerce.shopify.ext.ShopifyCustomer;
import io.github.astroryan.commerce.shopify.ext.ShopifyFulfillment;
import io.github.astroryan.commerce.shopify.ext.ShopifyOrder;
import io.github.astroryan.commerce.shopify.ext.ShopifyProduct;
import io.github.astroryan.commerce.shopify.ext.ShopifyVariant;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The one place that knows how the unified model and Shopify's Admin types of version 2026-10
 * correspond: what the adapter selects for each entity, and how the answer is read. The generated
 * types whose names the unified model also has ({@code Product}, {@code Order}, …) are written with
 * their package here.
 *
 * A response extension is filled from the same selection; nothing here causes a second request.
 */
final class ShopifyMapping {

    private ShopifyMapping() {
    }

    // ---- status tables: Shopify's value, as the stored schema lists them, to the unified one ----------------

    /** {@code EXPIRED} is an authorization that ran out without a payment, like {@code VOIDED}. */
    private static final Map<OrderDisplayFinancialStatus, PaymentStatus> PAYMENT = Map.of(
        OrderDisplayFinancialStatus.PENDING, PaymentStatus.PENDING,
        OrderDisplayFinancialStatus.AUTHORIZED, PaymentStatus.AUTHORIZED,
        OrderDisplayFinancialStatus.PARTIALLY_PAID, PaymentStatus.PARTIALLY_PAID,
        OrderDisplayFinancialStatus.PAID, PaymentStatus.PAID,
        OrderDisplayFinancialStatus.PARTIALLY_REFUNDED, PaymentStatus.PARTIALLY_REFUNDED,
        OrderDisplayFinancialStatus.REFUNDED, PaymentStatus.REFUNDED,
        OrderDisplayFinancialStatus.VOIDED, PaymentStatus.VOIDED,
        OrderDisplayFinancialStatus.EXPIRED, PaymentStatus.VOIDED);

    /**
     * The states in which nothing has been shipped yet are {@code UNFULFILLED}. {@code RESTOCKED} and
     * {@code FULFILLMENT_NOT_REQUIRED} have no unified counterpart and stay {@code UNKNOWN}; the raw value is in
     * {@code ShopifyOrder.displayFulfillmentStatus}.
     */
    private static final Map<OrderDisplayFulfillmentStatus, FulfillmentStatus> ORDER_FULFILLMENT = Map.of(
        OrderDisplayFulfillmentStatus.UNFULFILLED, FulfillmentStatus.UNFULFILLED,
        OrderDisplayFulfillmentStatus.OPEN, FulfillmentStatus.UNFULFILLED,
        OrderDisplayFulfillmentStatus.PENDING_FULFILLMENT, FulfillmentStatus.UNFULFILLED,
        OrderDisplayFulfillmentStatus.IN_PROGRESS, FulfillmentStatus.UNFULFILLED,
        OrderDisplayFulfillmentStatus.ON_HOLD, FulfillmentStatus.UNFULFILLED,
        OrderDisplayFulfillmentStatus.SCHEDULED, FulfillmentStatus.UNFULFILLED,
        OrderDisplayFulfillmentStatus.REQUEST_DECLINED, FulfillmentStatus.UNFULFILLED,
        OrderDisplayFulfillmentStatus.PARTIALLY_FULFILLED, FulfillmentStatus.PARTIALLY_FULFILLED,
        OrderDisplayFulfillmentStatus.FULFILLED, FulfillmentStatus.FULFILLED);

    static ProductStatus productStatus(io.github.astroryan.commerce.shopify.admin.v2026_10.ProductStatus status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case ACTIVE -> ProductStatus.ACTIVE;
            case DRAFT -> ProductStatus.DRAFT;
            case ARCHIVED -> ProductStatus.ARCHIVED;
            // UNLISTED (reachable by link only) and values of later versions
            default -> ProductStatus.UNKNOWN;
        };
    }

    static io.github.astroryan.commerce.shopify.admin.v2026_10.ProductStatus productStatus(ProductStatus status) {
        if (status == null) {
            return null;
        }
        return switch (status) {
            case ACTIVE -> io.github.astroryan.commerce.shopify.admin.v2026_10.ProductStatus.ACTIVE;
            case DRAFT -> io.github.astroryan.commerce.shopify.admin.v2026_10.ProductStatus.DRAFT;
            case ARCHIVED -> io.github.astroryan.commerce.shopify.admin.v2026_10.ProductStatus.ARCHIVED;
            case UNKNOWN -> throw new IllegalArgumentException("UNKNOWN is not a status a product can be given");
        };
    }

    /** A cancelled order is {@code CANCELLED} whether or not it is also closed. */
    static OrderStatus orderStatus(io.github.astroryan.commerce.shopify.admin.v2026_10.Order order) {
        if (order.cancelledAt() != null) {
            return OrderStatus.CANCELLED;
        }
        return Boolean.TRUE.equals(order.closed()) ? OrderStatus.CLOSED : OrderStatus.OPEN;
    }

    /** Only a successful fulfillment is {@code FULFILLED}; a cancelled or failed one is {@code UNKNOWN}. */
    static FulfillmentStatus fulfillmentStatus(io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentStatus status) {
        return status == io.github.astroryan.commerce.shopify.admin.v2026_10.FulfillmentStatus.SUCCESS
            ? FulfillmentStatus.FULFILLED : FulfillmentStatus.UNKNOWN;
    }

    // ---- selections -----------------------------------------------------------------------------------------

    /**
     * @param variants how many variants of the product to ask for
     * @param images   how many media of the product to ask for
     */
    static void product(io.github.astroryan.commerce.shopify.admin.v2026_10.Product.Selection product, int variants, int images) {
        product.id().title().descriptionHtml().handle().status().vendor().tags().createdAt().updatedAt()
            .productType().templateSuffix().legacyResourceId().onlineStoreUrl()
            .seo(seo -> seo.title().description())
            .category(category -> category.id())
            .options(option -> option.name().values())
            .priceRangeV2(ShopifyMapping::currency)
            .variants(variants, ShopifyMapping::variant)
            .media(images, media -> media.alt().onMediaImage(image -> image.image(file -> file.url().altText())));
    }

    /** The shop's currency, which a variant's price does not carry itself: every product price is in it. */
    static void currency(io.github.astroryan.commerce.shopify.admin.v2026_10.ProductPriceRangeV2.Selection range) {
        range.minVariantPrice(price -> price.currencyCode());
    }

    static void variant(ProductVariant.Selection variant) {
        // barcode is deprecated in favour of the barcodes connection, which would cost two more points per variant
        variant.id().sku().barcode().price().compareAtPrice().inventoryQuantity().title()
            .selectedOptions(option -> option.name().value())
            .inventoryItem(item -> item.id().tracked());
    }

    /** A variant that is not read below its product: with the product's ID and currency. */
    static void variantWithProduct(ProductVariant.Selection variant) {
        variant(variant);
        variant.product(product -> product.id().priceRangeV2(ShopifyMapping::currency));
    }

    static void order(io.github.astroryan.commerce.shopify.admin.v2026_10.Order.Selection order, int lines) {
        order.id().name().cancelledAt().closed().displayFinancialStatus().displayFulfillmentStatus()
            .currencyCode().presentmentCurrencyCode().email().createdAt().updatedAt().sourceName().tags().note()
            .subtotalPriceSet(ShopifyMapping::shopMoney)
            .totalShippingPriceSet(ShopifyMapping::shopMoney)
            .totalTaxSet(ShopifyMapping::shopMoney)
            .totalPriceSet(ShopifyMapping::shopMoney)
            .customer(customer -> customer.id())
            .shippingAddress(ShopifyMapping::address)
            .lineItems(lines, line -> line.id().sku().title().quantity()
                .product(product -> product.id())
                .variant(variant -> variant.id())
                .originalUnitPriceSet(ShopifyMapping::shopMoney)
                .discountedTotalSet(ShopifyMapping::shopMoney));
    }

    private static void shopMoney(MoneyBag.Selection bag) {
        bag.shopMoney(money -> money.amount().currencyCode());
    }

    static void address(MailingAddress.Selection address) {
        address.name().company().address1().address2().city().province().zip().countryCodeV2().phone();
    }

    static void fulfillment(io.github.astroryan.commerce.shopify.admin.v2026_10.Fulfillment.Selection fulfillment) {
        fulfillment.id().status().displayStatus().createdAt()
            .order(order -> order.id())
            .trackingInfo(tracking -> tracking.number().company().url())
            .fulfillmentLineItems(ShopifyPageLimits.FULFILLMENT_LINES, line -> line.quantity().lineItem(item -> item.id()));
    }

    static void customer(io.github.astroryan.commerce.shopify.admin.v2026_10.Customer.Selection customer) {
        // Customer.email and .phone are deprecated in favour of these two objects
        customer.id().displayName().firstName().lastName().createdAt().updatedAt().tags().note().numberOfOrders()
            .amountSpent(money -> money.amount().currencyCode())
            .defaultEmailAddress(email -> email.emailAddress())
            .defaultPhoneNumber(phone -> phone.phoneNumber())
            .defaultAddress(ShopifyMapping::address);
    }

    // ---- reading --------------------------------------------------------------------------------------------

    static Product product(StoreRef store, io.github.astroryan.commerce.shopify.admin.v2026_10.Product source) {
        String currency = currency(source);
        Connection<ProductVariant> variants = source.variants();
        List<Image> images = new ArrayList<>();
        if (source.media() != null) {
            for (var media : source.media().nodes()) {
                if (media instanceof MediaImage image && image.image() != null) {
                    images.add(new Image(image.image().url(), image.image().altText() != null ? image.image().altText() : image.alt()));
                }
            }
        }
        return Product.builder().store(store).id(source.id()).title(source.title())
            .descriptionHtml(source.descriptionHtml()).handle(source.handle()).status(productStatus(source.status()))
            .vendor(source.vendor()).tags(source.tags())
            .options(source.options() == null ? List.of()
                : source.options().stream().map(option -> new ProductOption(option.name(), option.values())).toList())
            .variants(variants == null ? List.of()
                : variants.nodes().stream().map(variant -> variant(store, source.id(), currency, variant)).toList())
            .images(images)
            .createdAt(instant(source.createdAt())).updatedAt(instant(source.updatedAt()))
            .extension(new ShopifyProduct(source.productType(), source.templateSuffix(),
                source.seo() != null ? source.seo().title() : null, source.seo() != null ? source.seo().description() : null,
                source.category() != null ? source.category().id() : null, source.legacyResourceId(), source.onlineStoreUrl(),
                variants != null && variants.nextCursor() != null))
            .build();
    }

    static String currency(io.github.astroryan.commerce.shopify.admin.v2026_10.Product product) {
        var range = product == null ? null : product.priceRangeV2();
        return range == null || range.minVariantPrice() == null || range.minVariantPrice().currencyCode() == null
            ? null : range.minVariantPrice().currencyCode().name();
    }

    static Variant variant(StoreRef store, String productId, String currency, ProductVariant source) {
        return Variant.builder().store(store).id(source.id()).productId(productId).sku(source.sku())
            .barcode(source.barcode()).price(money(source.price(), currency))
            .compareAtPrice(money(source.compareAtPrice(), currency))
            .optionValues(source.selectedOptions() == null ? List.of()
                : source.selectedOptions().stream().map(option -> new OptionValue(option.name(), option.value())).toList())
            .inventoryQuantity(source.inventoryQuantity())
            .extension(new ShopifyVariant(source.inventoryItem() != null ? source.inventoryItem().tracked() : null,
                source.inventoryItem() != null ? source.inventoryItem().id() : null, source.title()))
            .build();
    }

    /** A variant read with {@link #variantWithProduct}. */
    static Variant variant(StoreRef store, ProductVariant source) {
        return variant(store, source.product() != null ? source.product().id() : null, currency(source.product()), source);
    }

    static Order order(StoreRef store, io.github.astroryan.commerce.shopify.admin.v2026_10.Order source) {
        Connection<LineItem> lines = source.lineItems();
        return Order.builder().store(store).id(source.id()).number(source.name()).status(orderStatus(source))
            .paymentStatus(source.displayFinancialStatus() == null ? PaymentStatus.UNKNOWN
                : PAYMENT.getOrDefault(source.displayFinancialStatus(), PaymentStatus.UNKNOWN))
            .fulfillmentStatus(source.displayFulfillmentStatus() == null ? FulfillmentStatus.UNKNOWN
                : ORDER_FULFILLMENT.getOrDefault(source.displayFulfillmentStatus(), FulfillmentStatus.UNKNOWN))
            .currency(source.currencyCode() != null ? source.currencyCode().name() : null)
            .subtotal(money(source.subtotalPriceSet())).shippingTotal(money(source.totalShippingPriceSet()))
            .taxTotal(money(source.totalTaxSet())).total(money(source.totalPriceSet()))
            .customerId(source.customer() != null ? source.customer().id() : null).email(source.email())
            .lines(lines == null ? List.of() : lines.nodes().stream().map(ShopifyMapping::line).toList())
            .shippingAddress(address(source.shippingAddress()))
            .createdAt(instant(source.createdAt())).updatedAt(instant(source.updatedAt()))
            .cancelledAt(instant(source.cancelledAt()))
            .extension(new ShopifyOrder(name(source.displayFinancialStatus()), name(source.displayFulfillmentStatus()),
                source.sourceName(), source.tags(), source.note(),
                source.presentmentCurrencyCode() != null ? source.presentmentCurrencyCode().name() : null,
                lines != null && lines.nextCursor() != null))
            .build();
    }

    private static OrderLine line(LineItem source) {
        return OrderLine.builder().id(source.id())
            .productId(source.product() != null ? source.product().id() : null)
            .variantId(source.variant() != null ? source.variant().id() : null)
            .sku(source.sku()).title(source.title()).quantity(source.quantity())
            .unitPrice(money(source.originalUnitPriceSet())).total(money(source.discountedTotalSet()))
            .build();
    }

    static Fulfillment fulfillment(StoreRef store, io.github.astroryan.commerce.shopify.admin.v2026_10.Fulfillment source) {
        var tracking = source.trackingInfo() == null || source.trackingInfo().isEmpty() ? null : source.trackingInfo().get(0);
        return Fulfillment.builder().store(store).id(source.id())
            .orderId(source.order() != null ? source.order().id() : null)
            .status(fulfillmentStatus(source.status()))
            .trackingNumber(tracking != null ? tracking.number() : null)
            .trackingCompany(tracking != null ? tracking.company() : null)
            .trackingUrl(tracking != null ? tracking.url() : null)
            .lines(source.fulfillmentLineItems() == null ? List.of() : source.fulfillmentLineItems().nodes().stream()
                .map(line -> new FulfillmentLine(line.lineItem() != null ? line.lineItem().id() : null, line.quantity())).toList())
            .createdAt(instant(source.createdAt()))
            .extension(new ShopifyFulfillment(name(source.status()), name(source.displayStatus())))
            .build();
    }

    static Customer customer(StoreRef store, io.github.astroryan.commerce.shopify.admin.v2026_10.Customer source) {
        return Customer.builder().store(store).id(source.id())
            .email(source.defaultEmailAddress() != null ? source.defaultEmailAddress().emailAddress() : null)
            .phone(source.defaultPhoneNumber() != null ? source.defaultPhoneNumber().phoneNumber() : null)
            .fullName(source.displayName()).firstName(source.firstName()).lastName(source.lastName())
            .defaultAddress(address(source.defaultAddress()))
            .createdAt(instant(source.createdAt())).updatedAt(instant(source.updatedAt()))
            .extension(new ShopifyCustomer(source.tags(), source.note(), number(source.numberOfOrders()),
                source.amountSpent() == null ? null
                    : money(source.amountSpent().amount(), name(source.amountSpent().currencyCode()))))
            .build();
    }

    static Address address(MailingAddress source) {
        if (source == null) {
            return null;
        }
        return new Address(source.name(), source.company(), source.address1(), source.address2(), source.city(),
            source.province(), source.zip(), name(source.countryCodeV2()), source.phone());
    }

    private static Money money(MoneyBag bag) {
        return bag == null || bag.shopMoney() == null ? null
            : money(bag.shopMoney().amount(), name(bag.shopMoney().currencyCode()));
    }

    static Money money(BigDecimal amount, String currency) {
        return amount == null ? null : new Money(amount, currency);
    }

    private static Instant instant(OffsetDateTime time) {
        return time == null ? null : time.toInstant();
    }

    private static String name(Enum<?> value) {
        return value == null ? null : value.name();
    }

    // UnsignedInt64 arrives as a string
    private static Long number(String value) {
        try {
            return value == null ? null : Long.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
