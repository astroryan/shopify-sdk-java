package io.github.astroryan.commerce.shoplineasia.storefront;

import com.fasterxml.jackson.core.type.TypeReference;
import io.github.astroryan.commerce.http.RestCall;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.http.RestResponse;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Adds the two tokens of the Storefront API to every call: {@code X-Storefront-Token}, which
 * names the store and the app and does not expire, and for a logged-in customer
 * {@code X-Customer-Token}. They are given per client and are not kept in the token store, whose
 * entry for the store is the Open API token.
 *
 * Source: https://shopline-developers.readme.io/docs/introduction_storefront_api and the security
 * schemes of {@code spec/storefront.json} (read 2026-12-09). Not confirmed with a live store.
 */
public final class ShoplineAsiaStorefrontInvoker implements RestInvoker {

    static final String STOREFRONT_TOKEN_HEADER = "X-Storefront-Token";
    static final String CUSTOMER_TOKEN_HEADER = "X-Customer-Token";

    private final RestInvoker delegate;
    private final String storefrontToken;
    private final String customerToken;

    /** @param customerToken null for a guest */
    public ShoplineAsiaStorefrontInvoker(RestInvoker delegate, String storefrontToken, String customerToken) {
        this.delegate = Objects.requireNonNull(delegate, "delegate");
        this.storefrontToken = Objects.requireNonNull(storefrontToken, "storefrontToken");
        this.customerToken = customerToken;
    }

    @Override
    public <T> Mono<RestResponse<T>> invoke(RestCall call, TypeReference<T> type) {
        Map<String, String> headers = new LinkedHashMap<>(call.headers());
        headers.put(STOREFRONT_TOKEN_HEADER, storefrontToken);
        if (customerToken != null) {
            headers.put(CUSTOMER_TOKEN_HEADER, customerToken);
        }
        return delegate.invoke(new RestCall(call.operation(), call.method(), call.pathTemplate(), call.pathParams(),
            call.queryParams(), headers, call.body(), call.replaySafety()), type);
    }
}
