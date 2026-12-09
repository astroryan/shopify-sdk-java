package io.github.astroryan.commerce.shoplineasia;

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
import io.github.astroryan.commerce.shoplineasia.openapi.ShoplineAsiaOpenApi;
import io.github.astroryan.commerce.shoplineasia.openapi.api.MerchantsApi.GetMerchantRequest;
import io.github.astroryan.commerce.shoplineasia.storefront.admin.ShoplineAsiaStorefrontAdminApi;

import java.time.ZoneId;
import java.util.function.Supplier;

/**
 * The unified API of one SHOPLINE Asia store, on the generated Open API client. It holds no state
 * but the store; what must outlive it (the store's default language) is kept by the adapter.
 */
final class ShoplineAsiaCommerceClient implements CommerceClient {

    /**
     * What SHOPLINE Asia supports. Every operation exists; the notes name the limits, and a call
     * that runs into one is refused before anything is sent.
     */
    static final Capabilities CAPABILITIES = Capabilities.builder()
        .supported(Capability.PRODUCT_GET, Capability.PRODUCT_LIST, Capability.PRODUCT_UPDATE, Capability.PRODUCT_DELETE,
            Capability.VARIANT_DELETE, Capability.LOCATION_LIST, Capability.ORDER_GET, Capability.ORDER_LIST,
            Capability.CUSTOMER_GET, Capability.CUSTOMER_LIST, Capability.CUSTOMER_DELETE, Capability.WEBHOOK_UNSUBSCRIBE)
        .limited(Capability.PRODUCT_CREATE, "a product is created without variations: one variant without option values, "
            + "whose price is required; options and a second variant are rejected; add variations with variants().create. "
            + "Prices are in the store's currency: another currency is rejected")
        .limited(Capability.VARIANT_LIST, "read from the product; a product without variations shows itself as its one variant")
        .limited(Capability.VARIANT_GET, "read from the product")
        .limited(Capability.VARIANT_CREATE, "needs one to three option values; an option is 'color', 'size' or custom")
        .limited(Capability.VARIANT_UPDATE, "a barcode and the option values cannot be written; a product without "
            + "variations takes prices and SKU in separate updates")
        .limited(Capability.INVENTORY_GET, "one level without a location: the total of all warehouses")
        .limited(Capability.INVENTORY_SET, "the total of all warehouses: a locationId is rejected (per warehouse: native updateProductStocks)")
        .limited(Capability.INVENTORY_ADJUST, "the total of all warehouses: a locationId is rejected (per warehouse: native updateProductStocks)")
        .limited(Capability.ORDER_CANCEL, "the payment is refunded only with refund = true; the items are always "
            + "restocked: restock = false is rejected")
        .limited(Capability.FULFILLMENT_LIST, "an order has one delivery: at most one fulfillment, with the order's ID")
        .limited(Capability.FULFILLMENT_CREATE, "the whole order only: lines are rejected; with tracking data it is two "
            + "requests")
        .limited(Capability.FULFILLMENT_UPDATE_TRACKING, "notifyCustomer = true is rejected")
        .limited(Capability.CUSTOMER_CREATE, "one name field; the platform's welcome message is sent only with "
            + "ShoplineAsiaCustomer.sendWelcome = true")
        .limited(Capability.CUSTOMER_UPDATE, "a phone needs ShoplineAsiaCustomer.phoneCountryCode; defaultAddress is rejected")
        .limited(Capability.WEBHOOK_LIST, "one subscription per topic of a webhook")
        .limited(Capability.WEBHOOK_SUBSCRIBE, "the address must already answer the platform's verification request; "
            + "the topics ORDER_FULFILLED, INVENTORY_UPDATED and APP_UNINSTALLED are rejected")
        .limited(Capability.STORE_GET, "the platform has no time zone: timeZone is the one of ShoplineAsiaApp.timeZone, "
            + "or null")
        .build();

    private final ShoplineAsiaSupport support;
    private final Supplier<ShoplineAsiaStorefrontAdminApi> storefrontAdmin;
    private final ShoplineAsiaProductOperations products;
    private final ShoplineAsiaOrderOperations orders;
    private final ShoplineAsiaProductMapper productMapper;
    private final ShoplineAsiaOrderMapper orderMapper;

    private final ZoneId timeZone;

    /** @param timeZone the zone the application configured for its stores, or null: the platform names none */
    ShoplineAsiaCommerceClient(ShoplineAsiaSupport support, Supplier<ShoplineAsiaStorefrontAdminApi> storefrontAdmin,
                               ZoneId timeZone) {
        this.support = support;
        this.storefrontAdmin = storefrontAdmin;
        this.timeZone = timeZone;
        this.productMapper = new ShoplineAsiaProductMapper(support);
        this.orderMapper = new ShoplineAsiaOrderMapper(support);
        this.products = new ShoplineAsiaProductOperations(support, productMapper);
        this.orders = new ShoplineAsiaOrderOperations(support, orderMapper);
    }

    @Override
    public StoreRef store() {
        return support.store;
    }

    @Override
    public Capabilities capabilities() {
        return CAPABILITIES;
    }

    @Override
    public ProductOperations products() {
        return products;
    }

    @Override
    public VariantOperations variants() {
        return new ShoplineAsiaVariantOperations(support, productMapper, products);
    }

    @Override
    public InventoryOperations inventory() {
        return new ShoplineAsiaInventoryOperations(support, products);
    }

    @Override
    public OrderOperations orders() {
        return orders;
    }

    @Override
    public FulfillmentOperations fulfillments() {
        return new ShoplineAsiaFulfillmentOperations(support, orderMapper, orders);
    }

    @Override
    public CustomerOperations customers() {
        return new ShoplineAsiaCustomerOperations(support);
    }

    @Override
    public WebhookSubscriptionOperations webhooks() {
        return new ShoplineAsiaWebhookOperations(support);
    }

    /** Always asks the platform: Get Merchant, one request. */
    @Override
    public StoreOperations storeInfo() {
        return () -> support.call(Capability.STORE_GET, () -> support.api.merchants()
            .getMerchant(GetMerchantRequest.builder().merchantId(support.store.storeId()).build())
            .map(merchant -> ShoplineAsiaStoreFacts.storeInfo(merchant, timeZone)));
    }

    @Override
    public <N> N unwrap(Class<N> nativeClientType) {
        if (nativeClientType == ShoplineAsiaOpenApi.class) {
            return nativeClientType.cast(support.api);
        }
        if (nativeClientType == ShoplineAsiaStorefrontAdminApi.class) {
            return nativeClientType.cast(storefrontAdmin.get());
        }
        throw new IllegalArgumentException("SHOPLINE Asia has no native client of type " + nativeClientType.getName()
            + "; it has " + ShoplineAsiaOpenApi.class.getName() + " and " + ShoplineAsiaStorefrontAdminApi.class.getName());
    }
}
