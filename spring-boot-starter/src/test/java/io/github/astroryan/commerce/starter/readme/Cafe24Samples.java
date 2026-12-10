package io.github.astroryan.commerce.starter.readme;

import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.GetOrdersRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.GetOrdersResponse;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Product;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Shop;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.net.URI;
import java.util.List;
import java.util.Map;

/** The Cafe24 samples of README.md; see {@link CommonSamples}. */
final class Cafe24Samples {

    private final CommerceRuntime runtime = CommerceRuntime.builder().build();

    Cafe24 setup() {
        // tag::cafe24-setup[]
        Cafe24 cafe24 = Cafe24.create(Cafe24App.builder()
                .clientId(System.getenv("CAFE24_CLIENT_ID"))
                .clientSecret(System.getenv("CAFE24_CLIENT_SECRET"))
                .scopes("read_product", "write_product", "read_order")     // without the "mall." prefix
                .redirectUri("https://app.example/cafe24/callback")
                .webhookKey(System.getenv("CAFE24_WEBHOOK_KEY"))           // without it every webhook is refused
                .build(), runtime);
        StoreRef store = StoreRef.of(Platform.CAFE24, "acmemall");         // the mall ID
        // end::cafe24-setup[]
        store.storeId();
        return cafe24;
    }

    // tag::cafe24-auth[]
    /** Step 1: Cafe24 opens the app from the mall admin. The request is verified; then send the operator on. */
    URI launch(Cafe24 cafe24, Map<String, String> queryParameters, String state) {
        StoreRef store = cafe24.auth().verifyAppLaunch(queryParameters);
        return cafe24.auth().authorizationUrl(store, state);
    }

    /** Step 2: Cafe24 calls the redirect URI. The code is exchanged and the token pair saved. */
    Mono<StoreToken> callback(Cafe24 cafe24, StoreRef store, Map<String, String> queryParameters, String state) {
        return cafe24.auth().complete(store, queryParameters, state);
    }
    // end::cafe24-auth[]

    // tag::cafe24-unified[]
    Mono<Page<Product>> products(Cafe24 cafe24, StoreRef store) {
        CommerceClient client = Commerce.of(cafe24.adapter()).client(store);
        return client.products().list(ProductQuery.builder().pageSize(50).build());
    }
    // end::cafe24-unified[]

    // tag::cafe24-extension[]
    Mono<Product> create(CommerceClient client) {
        return client.products().create(CreateProduct.builder()
                .title("Linen shirt")
                .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39000", "KRW")).build())
                // Cafe24 requires a supply price: without this extension the call fails before any request
                .extension(Cafe24Product.builder().supplyPrice(new BigDecimal("21000")).taxType("A").build())
                .scope(new Cafe24Shop(2))            // optional: another shop of a multi-shop mall
                .build());
    }
    // end::cafe24-extension[]

    // tag::cafe24-rest[]
    Mono<GetOrdersResponse> nativeOrders(Cafe24 cafe24, StoreRef store) {
        // the generated Admin API client (REST; Cafe24 has no GraphQL API): 533 operations of version 2026-09-01
        return cafe24.admin(store).orderOrders().getOrders(GetOrdersRequest.builder()
                .startDate("2026-12-01").endDate("2026-12-09").embed("items,receivers").limit(100).build());
    }
    // end::cafe24-rest[]

    // tag::cafe24-webhook[]
    /** @return the HTTP status to answer with */
    int receive(Cafe24 cafe24, byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
        VerifiedWebhook webhook;
        try {
            webhook = cafe24.webhookVerifier().verify(new WebhookRequest(body, headers, query));
        } catch (WebhookVerificationException e) {
            return 401;
        }
        // SHARED_KEY: the sender knew the app's webhook key, but Cafe24 signs nothing, so the body proves
        // nothing. Treat it as a hint and read the resource through the API before acting on it.
        if (webhook.assurance() == WebhookAssurance.SHARED_KEY) {
            enqueueRefresh(webhook.store(), webhook.topic());
        }
        return 200;
    }
    // end::cafe24-webhook[]

    private void enqueueRefresh(StoreRef store, String topic) {
    }
}
