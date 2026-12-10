package io.github.astroryan.commerce.cafe24.contract;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.cafe24.Cafe24TestSupport;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Fulfillment;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Product;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Variant;
import io.github.astroryan.commerce.contract.MockContractBackend;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.observe.CommerceListener;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

/**
 * The Cafe24 adapter on the contract kit's mock server. The fixtures under
 * {@code src/test/resources/contract/} are written by {@code cafe24/spec/tools/contract_fixtures.py}
 * from the examples of the committed specification; the IDs here are the ones those examples use.
 */
final class Cafe24MockBackend extends MockContractBackend {

    static final StoreRef STORE = StoreRef.of(Platform.CAFE24, "acmemall");
    /** "Now" of the adapter, the end of an order search without {@code createdBefore}: 12:00 in Seoul. */
    static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");

    private static final Cafe24App APP = Cafe24App.builder().clientId("app-id").clientSecret("app-secret").build();

    private CommerceRuntime runtime;

    @Override
    protected CommerceClient createClient(String baseUrl, CommerceListener listener) {
        runtime = CommerceRuntime.builder().listener(listener).clock(clock()).build();
        runtime.tokenStore().save(STORE, StoreToken.nonExpiring("contract-token")).block();
        return Cafe24TestSupport.create(APP, runtime, baseUrl, Clock.fixed(NOW, ZoneOffset.UTC)).adapter().client(STORE);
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
            sample = CreateProduct.builder().title("sdk-contract-product").descriptionHtml("<p>sdk-contract</p>")
                .status(ProductStatus.ACTIVE)
                .variant(CreateVariant.builder().sku("sdk-contract-sku").price(Money.of("11000.00", "KRW"))
                    .extension(Cafe24Variant.builder().useInventory("T").build()).build())
                .extension(Cafe24Product.builder().supplyPrice(new BigDecimal("9000.00")).build()).build();
        } else if (type == CreateVariant.class) {
            sample = CreateVariant.builder().sku("sdk-contract-variant").price(Money.of("12000.00", "KRW")).build();
        } else if (type == CreateCustomer.class) {
            sample = CreateCustomer.builder().email("sdk-contract@example.com").fullName("sdk-contract customer").build();
        } else if (type == UpdateCustomer.class) {
            sample = UpdateCustomer.builder().phone("010-0000-0000").build();
        } else if (type == CancelOrder.class) {
            sample = CancelOrder.builder().reason("sdk-contract-cancel").restock(true).build();
        } else if (type == CreateFulfillment.class) {
            sample = CreateFulfillment.builder().trackingNumber("sdk-contract-101080903")
                .extension(Cafe24Fulfillment.of("0001")).build();
        } else if (type == UpdateTracking.class) {
            sample = UpdateTracking.builder().trackingNumber("sdk-contract-101080904")
                .extension(Cafe24Fulfillment.of("0001")).build();
        } else if (type == URI.class) {
            sample = URI.create("https://sdk-contract.example/webhooks/cafe24");
        } else {
            throw new IllegalArgumentException("No sample of " + type.getName());
        }
        return type.cast(sample);
    }

    /** A second variant, a location where there are none, and a message to the customer that the API cannot send. */
    @Override
    public List<RefusedValue> refusedValues(CommerceClient client) {
        CreateProduct product = sample(CreateProduct.class);
        CreateProduct twoVariants = new CreateProduct(product.title(), product.descriptionHtml(), product.handle(),
            product.status(), product.vendor(), product.tags(), product.options(),
            List.of(product.variants().get(0), sample(CreateVariant.class)), product.images(), product.extensions(), product.scope());
        return List.of(
            new RefusedValue("variants", () -> client.products().create(twoVariants)),
            new RefusedValue("locationId", () -> client.inventory().set(seedId(Seed.PRODUCT), seedId(Seed.VARIANT),
                SetInventory.builder().locationId("1").quantity(1).build())),
            new RefusedValue("notifyCustomer", () -> client.orders().cancel(seedId(Seed.CANCELLABLE_ORDER),
                CancelOrder.builder().notifyCustomer(true).build())));
    }

    /** Cafe24's order search has no sort parameter: the windows are newest first, a page inside one is Cafe24's. */
    @Override
    public boolean listsOrdersNewestFirst() {
        return false;
    }

    @Override
    public String seedId(Seed seed) {
        return switch (seed) {
            case PRODUCT -> "20";
            case VARIANT -> "P000000R000C";
            case CUSTOMER -> "sampleid";
            case ORDER -> "20170710-0000013";
            case CANCELLABLE_ORDER -> "20190805-0000011";
            case UNSHIPPED_ORDER -> "20180627-0000017";
        };
    }

    @Override
    public String missingId(Seed kind) {
        return switch (kind) {
            case PRODUCT -> "999999";
            case VARIANT -> "P000000R999Z";
            case CUSTOMER -> "sdk-contract-missing";
            case ORDER, CANCELLABLE_ORDER, UNSHIPPED_ORDER -> "20991231-0000001";
        };
    }
}
