package io.github.astroryan.commerce.contract.mock;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.contract.MockContractBackend;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.observe.CommerceListener;

import java.util.List;

/**
 * What a platform module writes to run the contract classes in mock mode: how its adapter is built
 * on the mock server's URL, and what the store of its fixtures holds.
 */
final class SampleMockBackend extends MockContractBackend {

    static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, "sample-store");

    private final String token;
    private CommerceRuntime runtime;

    SampleMockBackend() {
        this("sample-token");
    }

    SampleMockBackend(String token) {
        this.token = token;
    }

    @Override
    protected CommerceClient createClient(String baseUrl, CommerceListener listener) {
        runtime = CommerceRuntime.builder().listener(listener).build();
        ApiCallExecutor executor = ApiCallExecutor.builder()
                .transport(runtime.transport())
                .authorizer((call, storeToken) -> call.withHeader("Authorization", "Bearer " + token))
                .listeners(runtime.listeners())
                .build();
        RestInvoker invoker = RestInvoker.create(executor, runtime.mapper(), STORE, baseUrl + "/api");
        return new SampleRestClient(STORE, invoker, CommerceListener.extensionIgnored(runtime.listeners()));
    }

    @Override
    public void close() {
        super.close();
        if (runtime != null) {
            runtime.close();
            runtime = null;
        }
    }

    /** The sample platform creates nothing, so the scenarios that run on it ask for no sample. */
    @Override
    public <T> T sample(Class<T> requestType) {
        throw new IllegalArgumentException("No sample for " + requestType.getName());
    }

    @Override
    public List<RefusedValue> refusedValues(CommerceClient client) {
        return List.of(new RefusedValue("handle",
                () -> client.products().update("p1", UpdateProduct.builder().handle("sdk-contract").build())));
    }

    @Override
    public String seedId(Seed seed) {
        return switch (seed) {
            case PRODUCT -> "p1";
            case VARIANT -> "v1";
            case CUSTOMER -> "c1";
            case ORDER, CANCELLABLE_ORDER, UNSHIPPED_ORDER -> "o1";
        };
    }

    @Override
    public String missingId(Seed kind) {
        return "missing";
    }
}
