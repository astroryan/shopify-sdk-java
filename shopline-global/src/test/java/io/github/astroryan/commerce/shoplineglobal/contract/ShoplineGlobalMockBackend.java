package io.github.astroryan.commerce.shoplineglobal.contract;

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
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobalApp;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalCustomer;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalProduct;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalVariant;

import java.net.URI;
import java.util.List;

/**
 * The SHOPLINE global adapter on the shared mock-server backend: the store {@code acme}, whose fixtures are
 * in {@code src/test/resources/contract/}. The IDs are the ones of the fixtures, which take them from the
 * examples of the stored specification.
 */
final class ShoplineGlobalMockBackend extends MockContractBackend {

    static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");

    private static final ShoplineGlobalApp APP = ShoplineGlobalApp.builder().appKey("contract-app-key")
        .appSecret("contract-app-secret").build();

    private CommerceRuntime runtime;

    @Override
    protected CommerceClient createClient(String baseUrl, CommerceListener listener) {
        runtime = CommerceRuntime.builder().listener(listener).clock(clock()).build();
        runtime.tokenStore().save(STORE, StoreToken.nonExpiring("contract-token")).block();
        return ShoplineGlobal.create(APP, runtime, baseUrl).adapter().client(STORE);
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
            sample = CreateProduct.builder()
                .title("sdk-contract-product")
                .descriptionHtml("<p>sdk-contract</p>")
                .status(ProductStatus.DRAFT)
                .options(List.of(new ProductOption("Size", List.of("M"))))
                .variant(CreateVariant.builder().sku("sdk-contract-sku").price(Money.of("10.11", "USD"))
                    .optionValues(List.of(new OptionValue("Size", "M")))
                    .extension(ShoplineGlobalVariant.builder().inventoryTracker(true).build()).build())
                .extension(ShoplineGlobalProduct.builder().subtitle("sdk-contract-subtitle").build())
                .build();
        } else if (type == CreateVariant.class) {
            sample = CreateVariant.builder().sku("sdk-contract-sku-2").price(Money.of("12.00", "USD"))
                .optionValues(List.of(new OptionValue("Size", "L"))).build();
        } else if (type == CreateCustomer.class) {
            sample = CreateCustomer.builder().email("sdk-contract-customer@example.com").firstName("Sdk").lastName("Contract")
                .extension(ShoplineGlobalCustomer.builder().tags("sdk-contract").build()).build();
        } else if (type == UpdateCustomer.class) {
            sample = UpdateCustomer.builder().phone("0012025550123").firstName("Updated").build();
        } else if (type == CancelOrder.class) {
            sample = CancelOrder.builder().reason("customer").restock(true).build();
        } else if (type == CreateFulfillment.class) {
            sample = CreateFulfillment.builder().trackingNumber("SDK-CONTRACT-1").trackingCompany("DHL").build();
        } else if (type == UpdateTracking.class) {
            sample = UpdateTracking.builder().trackingNumber("SDK-CONTRACT-2").build();
        } else if (type == URI.class) {
            sample = URI.create("https://sdk-contract.example/webhooks/shopline-global");
        } else {
            throw new IllegalArgumentException("No sample of " + type.getName());
        }
        return type.cast(sample);
    }

    /** A fulfillment line without a quantity, a stock write without a location, a notification that does not exist. */
    @Override
    public List<RefusedValue> refusedValues(CommerceClient client) {
        return List.of(
            new RefusedValue("lines.quantity", () -> client.fulfillments().create(seedId(Seed.UNSHIPPED_ORDER),
                CreateFulfillment.builder().lines(List.of(new FulfillmentLine("7433", null))).build())),
            new RefusedValue("locationId", () -> client.inventory().set(seedId(Seed.PRODUCT), seedId(Seed.VARIANT),
                SetInventory.builder().quantity(1).build())),
            new RefusedValue("notifyCustomer", () -> client.fulfillments().updateTracking(seedId(Seed.UNSHIPPED_ORDER),
                "22067011542659047173883426", UpdateTracking.builder().trackingNumber("SDK-CONTRACT-2").notifyCustomer(true).build())));
    }

    @Override
    public String seedId(Seed seed) {
        return switch (seed) {
            case PRODUCT -> "16074999775283433032262925";
            case VARIANT -> "18074999775283936348752925";
            case CUSTOMER -> "4600604163";
            case ORDER -> "21066966839327957070363424";
            case CANCELLABLE_ORDER -> "21066966839327957070363425";
            case UNSHIPPED_ORDER -> "21066966839327957070363426";
        };
    }

    @Override
    public String missingId(Seed kind) {
        return switch (kind) {
            case PRODUCT -> "16000000000000000000000000";
            case VARIANT -> "18000000000000000000000000";
            case CUSTOMER -> "4600000000";
            default -> "21000000000000000000000000";
        };
    }
}
