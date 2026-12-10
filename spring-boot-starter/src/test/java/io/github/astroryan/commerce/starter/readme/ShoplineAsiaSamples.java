package io.github.astroryan.commerce.starter.readme;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.Customer;
import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.shoplineasia.ext.ShoplineAsiaCustomer;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.GetOrdersRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.GetOrdersResponse;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.List;
import java.util.Map;

/** The SHOPLINE Asia samples of README.md; see {@link CommonSamples}. */
final class ShoplineAsiaSamples {

    private final CommerceRuntime runtime = CommerceRuntime.builder().build();

    ShoplineAsia setup() {
        // tag::shopline-asia-setup[]
        ShoplineAsia shoplineAsia = ShoplineAsia.create(ShoplineAsiaApp
                .builder("my-handle")                                    // the User-Agent the platform requires
                .clientId(System.getenv("SHOPLINE_ASIA_CLIENT_ID"))      // the three app values: not needed
                .clientSecret(System.getenv("SHOPLINE_ASIA_CLIENT_SECRET"))   // for an integration by staff token
                .applicationId(System.getenv("SHOPLINE_ASIA_APPLICATION_ID"))
                .scopes("products", "orders", "customers")
                .redirectUri("https://app.example/shopline-asia/callback")
                .build(), runtime);
        StoreRef store = StoreRef.of(Platform.SHOPLINE_ASIA, "5d3594c276e7ec003b7021bf");   // the merchant ID
        // end::shopline-asia-setup[]
        store.storeId();
        return shoplineAsia;
    }

    // tag::shopline-asia-auth[]
    /** An app, step 1: send the merchant to this address. Keep the state in the merchant's session. */
    URI install(ShoplineAsia shoplineAsia, String state) {
        return shoplineAsia.auth().authorizationUrl(state);
    }

    /** An app, step 2: the callback. The code is exchanged and the token saved; the answer names the merchant. */
    Mono<StoreRef> callback(ShoplineAsia shoplineAsia, Map<String, String> queryParameters, String state) {
        return shoplineAsia.auth().complete(queryParameters, state);
    }

    /** Instead of an app: the access token a merchant made in the admin for their own store. */
    Mono<Void> staffToken(StoreRef store, String accessToken) {
        return runtime.tokenStore().save(store, StoreToken.nonExpiring(accessToken));
    }
    // end::shopline-asia-auth[]

    // tag::shopline-asia-unified[]
    Mono<StoreInfo> storeInfo(ShoplineAsia shoplineAsia, StoreRef store) {
        CommerceClient client = Commerce.of(shoplineAsia.adapter()).client(store);
        return client.storeInfo().get();
    }
    // end::shopline-asia-unified[]

    // tag::shopline-asia-extension[]
    Mono<Customer> create(CommerceClient client) {
        return client.customers().create(CreateCustomer.builder()
                .fullName("Mei Lin")
                .email("mei@example.com")
                .extension(ShoplineAsiaCustomer.builder().memo("met at the fair").sendWelcome(true).build())
                .build());
    }
    // end::shopline-asia-extension[]

    // tag::shopline-asia-rest[]
    Mono<GetOrdersResponse> nativeOrders(ShoplineAsia shoplineAsia, StoreRef store) {
        // the generated client of the Open API (REST; the platform has no GraphQL API)
        return shoplineAsia.openApi(store).orders().getOrders(GetOrdersRequest.builder().perPage(50).build());
    }
    // end::shopline-asia-rest[]

    // tag::shopline-asia-webhook[]
    /** @return the body to answer 200 with, or null to answer 401 */
    byte[] receive(ShoplineAsia shoplineAsia, byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
        VerifiedWebhook webhook;
        try {
            webhook = shoplineAsia.webhookVerifier().verify(new WebhookRequest(body, headers, query));   // ?sign= is in the query
        } catch (WebhookVerificationException e) {
            return null;
        }
        if (webhook.replyBody().isPresent()) {
            return webhook.replyBody().get();     // the subscription handshake: answer with these bytes as text/plain
        }
        enqueue(webhook.store(), webhook.topic(), webhook.json());
        return new byte[0];
    }
    // end::shopline-asia-webhook[]

    private void enqueue(StoreRef store, String topic, JsonNode payload) {
    }
}
