package io.github.astroryan.commerce.starter.readme;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobalApp;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.ProductApi.GetProductsRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetProductsResponse;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalProduct;
import io.github.astroryan.commerce.shoplineglobal.storefront.v20260901.Shop;
import io.github.astroryan.commerce.shoplineglobal.storefront.v20260901.StorefrontQueries;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.List;
import java.util.Map;

/** The SHOPLINE global samples of README.md; see {@link CommonSamples}. */
final class ShoplineGlobalSamples {

    private final CommerceRuntime runtime = CommerceRuntime.builder().build();

    ShoplineGlobal setup() {
        // tag::shopline-global-setup[]
        ShoplineGlobal shoplineGlobal = ShoplineGlobal.create(ShoplineGlobalApp.builder()
                .appKey(System.getenv("SHOPLINE_GLOBAL_APP_KEY"))
                .appSecret(System.getenv("SHOPLINE_GLOBAL_APP_SECRET"))
                .scopes("read_products", "write_products", "read_orders")
                .redirectUri("https://app.example/shopline/callback")
                .build(), runtime);
        StoreRef store = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");   // the handle of acme.myshopline.com
        // end::shopline-global-setup[]
        store.storeId();
        return shoplineGlobal;
    }

    // tag::shopline-global-auth[]
    /** Step 1: SHOPLINE opens the app URL. The request is verified; then send the merchant to the returned address. */
    URI install(ShoplineGlobal shoplineGlobal, Map<String, String> queryParameters, String state) {
        StoreRef store = shoplineGlobal.auth().verifyInstallRequest(queryParameters);
        return shoplineGlobal.auth().authorizationUrl(store, state);
    }

    /** Step 2: SHOPLINE calls the redirect URI. The callback is verified, the code exchanged, the token saved. */
    Mono<StoreToken> callback(ShoplineGlobal shoplineGlobal, StoreRef store, Map<String, String> queryParameters, String state) {
        return shoplineGlobal.auth().complete(store, queryParameters, state);
    }
    // end::shopline-global-auth[]

    // tag::shopline-global-unified[]
    Mono<Page<Product>> products(ShoplineGlobal shoplineGlobal, StoreRef store) {
        CommerceClient client = Commerce.of(shoplineGlobal.adapter()).client(store);
        return client.products().list(ProductQuery.builder().pageSize(50).build());
    }
    // end::shopline-global-unified[]

    // tag::shopline-global-extension[]
    Mono<Product> create(CommerceClient client) {
        return client.products().create(CreateProduct.builder()
                .title("Linen shirt")
                .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39.00", "USD")).build())
                .extension(ShoplineGlobalProduct.builder().subtitle("Washed linen").spu("LS").build())
                .build());
    }
    // end::shopline-global-extension[]

    // tag::shopline-global-rest[]
    Mono<GetProductsResponse> nativeProducts(ShoplineGlobal shoplineGlobal, StoreRef store) {
        // the generated Admin REST client: 446 operations of v20260901, grouped as the reference groups them
        return shoplineGlobal.admin(store).product()
                .getProducts(GetProductsRequest.builder().status("active").limit("50").build());
    }
    // end::shopline-global-rest[]

    // tag::shopline-global-graphql[]
    Mono<Shop> storefrontShop(ShoplineGlobal shoplineGlobal, StoreRef store, String storefrontAccessToken) {
        // the Storefront API is generated from its schema
        return shoplineGlobal.storefront(store, storefrontAccessToken)
                .execute(StorefrontQueries.shop().select(shop -> shop.id().name()));
    }

    Mono<JsonNode> adminGraphQl(ShoplineGlobal shoplineGlobal, StoreRef store) {
        // the Admin GraphQL API publishes no schema: a document and variables, read as JSON
        return shoplineGlobal.adminGraphQl(store).raw("query { shop { id name } }", Map.of());
    }
    // end::shopline-global-graphql[]

    // tag::shopline-global-webhook[]
    /** @return the HTTP status to answer with */
    int receive(ShoplineGlobal shoplineGlobal, byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
        try {
            VerifiedWebhook webhook = shoplineGlobal.webhookVerifier().verify(new WebhookRequest(body, headers, query));
            enqueue(webhook.store(), webhook.topic(), webhook.json());   // topic(): SHOPLINE's own name of the event
            return 200;
        } catch (WebhookVerificationException e) {
            return 401;
        }
    }
    // end::shopline-global-webhook[]

    private void enqueue(StoreRef store, String topic, JsonNode payload) {
    }
}
