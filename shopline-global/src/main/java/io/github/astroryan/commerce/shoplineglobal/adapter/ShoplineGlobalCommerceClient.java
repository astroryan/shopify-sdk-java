package io.github.astroryan.commerce.shoplineglobal.adapter;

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
import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.ShoplineGlobalAdminApi;
import io.github.astroryan.commerce.shoplineglobal.graphql.ShoplineGlobalAdminGraphQl;

import java.time.ZoneId;
import java.util.function.Supplier;

/**
 * The unified API of one SHOPLINE global store, on the generated Admin REST client. Every operation checks
 * its capability, then its extensions and values, then sends, in that order; the classes of the domains
 * ({@code ShoplineGlobalProducts} and the others) hold the mapping.
 */
final class ShoplineGlobalCommerceClient implements CommerceClient {

    private final ShoplineGlobalContext context;
    private final Supplier<ShoplineGlobalAdminGraphQl> adminGraphQl;

    ShoplineGlobalCommerceClient(ShoplineGlobalContext context, Supplier<ShoplineGlobalAdminGraphQl> adminGraphQl) {
        this.context = context;
        this.adminGraphQl = adminGraphQl;
    }

    @Override
    public StoreRef store() {
        return context.store;
    }

    @Override
    public Capabilities capabilities() {
        return context.capabilities;
    }

    @Override
    public ProductOperations products() {
        return new ShoplineGlobalProducts(context);
    }

    @Override
    public VariantOperations variants() {
        return new ShoplineGlobalVariants(context);
    }

    @Override
    public InventoryOperations inventory() {
        return new ShoplineGlobalInventory(context);
    }

    @Override
    public OrderOperations orders() {
        return new ShoplineGlobalOrders(context);
    }

    @Override
    public FulfillmentOperations fulfillments() {
        return new ShoplineGlobalFulfillments(context);
    }

    @Override
    public CustomerOperations customers() {
        return new ShoplineGlobalCustomers(context);
    }

    @Override
    public WebhookSubscriptionOperations webhooks() {
        return new ShoplineGlobalWebhooks(context);
    }

    @Override
    public StoreOperations storeInfo() {
        return () -> context.mono(Capability.STORE_GET, () -> context.api.store().queryStoreInformation()
            .filter(response -> response.getData() != null)
            .map(response -> {
                var data = response.getData();
                return new StoreInfo(data.getName(), data.getDomain(), data.getCurrency(),
                    data.getIanaTimezone() == null ? null : ZoneId.of(data.getIanaTimezone()), data.getLanguage());
            }));
    }

    /**
     * The native clients of the store: {@link ShoplineGlobalAdminApi} (Admin REST, the client this adapter
     * works on, with the store's throttle) and {@link ShoplineGlobalAdminGraphQl} (raw Admin GraphQL). The
     * Storefront client needs a Storefront token and comes from {@code ShoplineGlobal.storefront(..)}.
     */
    @Override
    public <N> N unwrap(Class<N> nativeClientType) {
        if (nativeClientType == ShoplineGlobalAdminApi.class) {
            return nativeClientType.cast(context.api);
        }
        if (nativeClientType == ShoplineGlobalAdminGraphQl.class) {
            return nativeClientType.cast(adminGraphQl.get());
        }
        throw new IllegalArgumentException("SHOPLINE global has no native client of type " + nativeClientType.getName()
            + "; it has " + ShoplineGlobalAdminApi.class.getName() + " and " + ShoplineGlobalAdminGraphQl.class.getName());
    }
}
