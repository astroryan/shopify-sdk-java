package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.contract.MockContractBackend;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shopify.ext.ShopifyProduct;
import io.github.astroryan.commerce.shopify.ext.ShopifyVariant;

import java.net.URI;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The Shopify adapter on the contract kit's mock server. The fixtures are in
 * {@code src/test/resources/contract/<scenario>/}; their paths are Shopify's
 * ({@code /admin/api/2026-10/graphql.json}), and each request file names the variables the adapter
 * must send. Idempotency keys are {@code contract-key-1}, {@code -2}, … per scenario.
 */
public final class ShopifyMockBackend extends MockContractBackend {

    public static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "sdk-contract.myshopify.com");
    private static final ShopifyApp APP = ShopifyApp.builder().clientId("contract-client").clientSecret("contract-secret").build();

    private CommerceRuntime runtime;

    @Override
    protected CommerceClient createClient(String baseUrl, CommerceListener listener) {
        runtime = CommerceRuntime.builder().listener(listener).clock(clock()).build();
        runtime.tokenStore().save(STORE, StoreToken.nonExpiring("contract-token")).block();
        AtomicInteger keys = new AtomicInteger();
        return Shopify.create(APP, runtime, baseUrl).adapter(() -> "contract-key-" + keys.incrementAndGet()).client(STORE);
    }

    @Override
    public void close() {
        super.close();
        if (runtime != null) {
            runtime.close();
            runtime = null;
        }
    }

    @Override
    public <T> T sample(Class<T> type) {
        Object sample;
        if (type == CreateProduct.class) {
            sample = CreateProduct.builder().title("sdk-contract-product").descriptionHtml("<p>Contract product.</p>")
                .status(ProductStatus.DRAFT)
                .variant(CreateVariant.builder().sku("sdk-contract-sku").price(Money.of("19.90", "USD"))
                    .extension(ShopifyVariant.tracked(true)).build())
                .extension(ShopifyProduct.builder().productType("sdk-contract").build())
                .build();
        } else if (type == CreateVariant.class) {
            // the sample product has Shopify's one default option, "Title"
            sample = CreateVariant.builder().sku("sdk-contract-sku-2").price(Money.of("21.90", "USD"))
                .optionValues(List.of(new OptionValue("Title", "sdk-contract-second"))).build();
        } else if (type == CreateCustomer.class) {
            sample = CreateCustomer.builder().email("sdk-contract@example.com").firstName("Sdk").lastName("Contract").build();
        } else if (type == UpdateCustomer.class) {
            sample = UpdateCustomer.builder().phone("+15555550100").lastName("Contract-Updated").build();
        } else if (type == CancelOrder.class) {
            sample = CancelOrder.builder().reason("CUSTOMER").restock(true).build();
        } else if (type == CreateFulfillment.class) {
            sample = CreateFulfillment.builder().trackingNumber("sdk-contract-track-1").trackingCompany("Other")
                .trackingUrl("https://sdk-contract.example/track/1").build();
        } else if (type == UpdateTracking.class) {
            sample = UpdateTracking.builder().trackingNumber("sdk-contract-track-2").trackingCompany("Other")
                .trackingUrl("https://sdk-contract.example/track/2").build();
        } else if (type == URI.class) {
            sample = URI.create("https://sdk-contract.example/webhooks/shopify");
        } else {
            throw new IllegalArgumentException("No sample of " + type.getName());
        }
        return type.cast(sample);
    }

    /** A stock write without a location, and a topic that is no unified one. */
    @Override
    public List<RefusedValue> refusedValues(CommerceClient client) {
        return List.of(
            new RefusedValue("locationId", () -> client.inventory().set(seedId(Seed.PRODUCT), seedId(Seed.VARIANT),
                SetInventory.builder().quantity(1).build())),
            new RefusedValue("topic", () -> client.webhooks().subscribe(WebhookTopic.UNKNOWN, sample(URI.class))));
    }

    @Override
    public String seedId(Seed seed) {
        return switch (seed) {
            case PRODUCT -> "gid://shopify/Product/1001";
            case VARIANT -> "gid://shopify/ProductVariant/2001";
            case CUSTOMER -> "gid://shopify/Customer/4001";
            case ORDER -> "gid://shopify/Order/5001";
            case CANCELLABLE_ORDER -> "gid://shopify/Order/5002";
            case UNSHIPPED_ORDER -> "gid://shopify/Order/5003";
        };
    }

    @Override
    public String missingId(Seed kind) {
        return switch (kind) {
            case PRODUCT -> "gid://shopify/Product/999999999";
            case VARIANT -> "gid://shopify/ProductVariant/999999999";
            case CUSTOMER -> "gid://shopify/Customer/999999999";
            case ORDER, CANCELLABLE_ORDER, UNSHIPPED_ORDER -> "gid://shopify/Order/999999999";
        };
    }
}
