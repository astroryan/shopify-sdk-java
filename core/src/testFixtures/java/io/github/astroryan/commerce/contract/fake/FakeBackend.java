package io.github.astroryan.commerce.contract.fake;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.ContractBackend;
import io.github.astroryan.commerce.contract.fake.FakeCommerceClient.Profile;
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

import java.net.URI;
import java.util.ArrayList;
import java.util.List;

/** The backend of the fake adapter: every scenario gets a new in-memory store. */
public final class FakeBackend implements ContractBackend {

    private final StoreRef store;
    private final Profile profile;
    private final List<Class<?>> ignored = new ArrayList<>();
    private FakeCommerceClient client;

    public FakeBackend(Platform platform, Profile profile) {
        this.store = StoreRef.of(platform, "fake-store");
        this.profile = profile;
    }

    @Override
    public CommerceClient client(String scenario) {
        ignored.clear();
        client = new FakeCommerceClient(store, profile, (target, extensionType) -> ignored.add(extensionType));
        return client;
    }

    @Override
    public <T> T sample(Class<T> requestType) {
        boolean restricted = profile == Profile.RESTRICTED;
        Object sample;
        if (requestType == CreateProduct.class) {
            CreateProduct.Builder product = CreateProduct.builder().title("sdk-contract-product")
                    .descriptionHtml("<p>Made by a contract scenario.</p>").status(ProductStatus.ACTIVE)
                    .variant(CreateVariant.builder().sku("sdk-contract-sku")
                            .price(Money.of("1000", FakeCommerceClient.CURRENCY)).build());
            sample = (restricted ? product.extension(new FakeProductExtension(store.platform(), "S-1")) : product).build();
        } else if (requestType == CreateVariant.class) {
            sample = CreateVariant.builder().sku("sdk-contract-sku-2")
                    .price(Money.of("1200", FakeCommerceClient.CURRENCY)).build();
        } else if (requestType == CreateCustomer.class) {
            sample = CreateCustomer.builder().email("sdk-contract@example.com").firstName("Contract").lastName("Scenario")
                    .build();
        } else if (requestType == UpdateCustomer.class) {
            sample = UpdateCustomer.builder().phone("+821000000000").build();
        } else if (requestType == CancelOrder.class) {
            sample = CancelOrder.builder().reason("sdk-contract").build();
        } else if (requestType == CreateFulfillment.class) {
            CreateFulfillment.Builder fulfillment = CreateFulfillment.builder().trackingNumber("SDK-CONTRACT-1")
                    .trackingCompany("Fake Express");
            sample = (restricted ? fulfillment.extension(new FakeFulfillmentExtension(store.platform(), "FX")) : fulfillment)
                    .build();
        } else if (requestType == UpdateTracking.class) {
            sample = UpdateTracking.builder().trackingNumber("SDK-CONTRACT-2").build();
        } else if (requestType == URI.class) {
            sample = URI.create("https://sdk-contract.example/webhooks");
        } else {
            throw new IllegalArgumentException("No sample for " + requestType.getName());
        }
        return requestType.cast(sample);
    }

    @Override
    public String seedId(Seed seed) {
        return switch (seed) {
            case PRODUCT -> "product-1";
            case VARIANT -> "variant-1";
            case CUSTOMER -> "customer-1";
            case ORDER -> "order-1";
            case CANCELLABLE_ORDER -> "order-2";
            case UNSHIPPED_ORDER -> "order-3";
        };
    }

    @Override
    public String missingId(Seed kind) {
        return "missing";
    }

    /** The full platform needs a location for a stock write; the restricted one has none and refuses one. */
    @Override
    public List<RefusedValue> refusedValues(CommerceClient client) {
        String locationId = profile == Profile.RESTRICTED ? FakeCommerceClient.LOCATION_ID : null;
        return List.of(new RefusedValue("locationId", () -> client.inventory().set("product-1", "variant-1",
                SetInventory.builder().locationId(locationId).quantity(1).build())));
    }

    /** The fake platform checks a price against its store at every write and keeps nothing, so time changes nothing. */
    @Override
    public void advanceClock(java.time.Duration time) {
    }

    @Override
    public int requestCount() {
        return client == null ? 0 : client.requestCount();
    }

    @Override
    public List<Class<?>> ignoredExtensions() {
        return List.copyOf(ignored);
    }

    /** The fake platform receives no HTTP request, so there is nothing to compare. */
    @Override
    public void verifyRecordedRequests(String scenario) {
    }
}
