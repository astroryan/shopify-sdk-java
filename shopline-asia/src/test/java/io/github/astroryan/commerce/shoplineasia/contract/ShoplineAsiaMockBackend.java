package io.github.astroryan.commerce.shoplineasia.contract;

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
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaProduct;

import java.net.URI;
import java.util.List;

/**
 * The store of the contract fixtures: a merchant in Taiwan whose default language is Traditional
 * Chinese and whose currency is TWD, a currency SHOPLINE Asia keeps without decimals. The fixtures
 * are in {@code src/test/resources/contract/}; their paths are the platform's real paths.
 */
public final class ShoplineAsiaMockBackend extends MockContractBackend {

    public static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, "61c56e7e7f33e700430d76ce");

    /** A product with two variations, as the documentation's payload of {@code product/remove} shows one. */
    static final String PRODUCT = "651150e49e161b00408e40bf";
    static final String CUSTOMER = "5ce0d084e388096bdb229a59";
    static final String ORDER = "5d8c8b3be388095d25acbc89";
    static final String CANCELLABLE_ORDER = "5d8c8b3be388095d25acbc90";
    static final String UNSHIPPED_ORDER = "5d8c8b3be388095d25acbc91";
    static final String MISSING = "000000000000000000000000";

    private CommerceRuntime runtime;

    @Override
    protected CommerceClient createClient(String baseUrl, CommerceListener listener) {
        runtime = CommerceRuntime.builder().listener(listener).clock(clock()).build();
        runtime.tokenStore().save(STORE, StoreToken.nonExpiring("contract-token")).block();
        return ShoplineAsia.create(ShoplineAsiaApp.builder("sdk-contract").build(), runtime, baseUrl).adapter().client(STORE);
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
    public <T> T sample(Class<T> requestType) {
        Object sample;
        if (requestType == CreateProduct.class) {
            sample = CreateProduct.builder().title("sdk-contract-product").descriptionHtml("<p>sdk-contract</p>")
                .status(ProductStatus.ACTIVE)
                .variant(CreateVariant.builder().sku("sdk-contract-sku").price(Money.of("1000", "TWD")).build())
                .extension(ShoplineAsiaProduct.builder().unlimitedQuantity(false).build())
                .build();
        } else if (requestType == CreateVariant.class) {
            sample = CreateVariant.builder().sku("sdk-contract-sku-red").price(Money.of("1200", "TWD"))
                .optionValues(List.of(new OptionValue("Color", "sdk-contract-red"))).build();
        } else if (requestType == CreateCustomer.class) {
            sample = CreateCustomer.builder().email("sdk-contract@example.com").fullName("sdk-contract customer").build();
        } else if (requestType == UpdateCustomer.class) {
            sample = UpdateCustomer.builder().fullName("sdk-contract customer updated").build();
        } else if (requestType == CancelOrder.class) {
            sample = CancelOrder.builder().reason("sdk-contract").build();
        } else if (requestType == CreateFulfillment.class) {
            sample = CreateFulfillment.builder().trackingNumber("sdk-contract-0001").trackingCompany("DHL")
                .trackingUrl("https://tracking.example/sdk-contract-0001").build();
        } else if (requestType == UpdateTracking.class) {
            sample = UpdateTracking.builder().trackingNumber("sdk-contract-0002").build();
        } else if (requestType == URI.class) {
            sample = URI.create("https://sdk-contract.example/webhooks/shopline-asia");
        } else {
            throw new IllegalArgumentException("No sample for " + requestType.getName());
        }
        return requestType.cast(sample);
    }

    /**
     * The three cases that failed as "unsupported" before the decision of 2026-12-09 (options on a product, lines on a
     * fulfillment, a topic without a platform topic), and a stock write with a location.
     */
    @Override
    public List<RefusedValue> refusedValues(CommerceClient client) {
        CreateProduct product = sample(CreateProduct.class);
        CreateProduct withOptions = new CreateProduct(product.title(), product.descriptionHtml(), product.handle(),
            product.status(), product.vendor(), product.tags(), List.of(new ProductOption("Color", List.of("red"))),
            product.variants(), product.images(), product.extensions(), product.scope());
        return List.of(
            new RefusedValue("options", () -> client.products().create(withOptions)),
            new RefusedValue("lines", () -> client.fulfillments().create(UNSHIPPED_ORDER,
                CreateFulfillment.builder().lines(List.of(new FulfillmentLine("line-1", 1))).build())),
            new RefusedValue("topic", () -> client.webhooks().subscribe(WebhookTopic.ORDER_FULFILLED, sample(URI.class))),
            new RefusedValue("locationId", () -> client.inventory().set(PRODUCT, seedId(Seed.VARIANT),
                SetInventory.builder().locationId("LaB123").quantity(1).build())));
    }

    @Override
    public String seedId(Seed seed) {
        return switch (seed) {
            case PRODUCT -> PRODUCT;
            case VARIANT -> "651150e3bd2c470021204875";
            case CUSTOMER -> CUSTOMER;
            case ORDER -> ORDER;
            case CANCELLABLE_ORDER -> CANCELLABLE_ORDER;
            case UNSHIPPED_ORDER -> UNSHIPPED_ORDER;
        };
    }

    @Override
    public String missingId(Seed kind) {
        return MISSING;
    }
}
