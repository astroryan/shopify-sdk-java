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
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shopify.Shopify;
import io.github.astroryan.commerce.shopify.ShopifyApp;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.Shop;
import io.github.astroryan.commerce.shopify.ext.ShopifyProduct;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.List;
import java.util.Map;

/** The Shopify samples of README.md; see {@link CommonSamples}. */
final class ShopifySamples {

    private final CommerceRuntime runtime = CommerceRuntime.builder().build();

    Shopify setup() {
        // tag::shopify-setup[]
        Shopify shopify = Shopify.create(ShopifyApp.builder()
                .clientId(System.getenv("SHOPIFY_CLIENT_ID"))
                .clientSecret(System.getenv("SHOPIFY_CLIENT_SECRET"))
                .scopes("read_products", "write_products", "read_orders")
                .redirectUri(URI.create("https://app.example/shopify/callback"))
                .build(), runtime);
        StoreRef store = StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com");   // the shop domain
        // end::shopify-setup[]
        store.storeId();
        return shopify;
    }

    // tag::shopify-auth[]
    /** Step 1: send the merchant to this address. Keep the state in the merchant's session. */
    URI install(Shopify shopify, StoreRef store, String state) {
        return shopify.auth().authorizationUrl(store, state);
    }

    /** Step 2: Shopify calls the redirect URI. The callback is verified, the code exchanged, the token saved. */
    Mono<StoreToken> callback(Shopify shopify, StoreRef store, Map<String, String> queryParameters, String state) {
        return shopify.auth().complete(store, queryParameters, state);
    }

    /** Instead of the flow, for a custom app whose token was made in the Shopify admin. */
    Mono<Void> customApp(StoreRef store, String adminApiAccessToken) {
        return runtime.tokenStore().save(store, StoreToken.nonExpiring(adminApiAccessToken));
    }
    // end::shopify-auth[]

    // tag::shopify-unified[]
    Mono<Order> order(Shopify shopify, StoreRef store, String orderId) {
        CommerceClient client = Commerce.of(shopify.adapter()).client(store);
        return client.orders().get(orderId);          // "gid://shopify/Order/450789469"; empty when there is none
    }
    // end::shopify-unified[]

    // tag::shopify-extension[]
    Mono<Product> create(CommerceClient client) {
        return client.products().create(CreateProduct.builder()
                .title("Linen shirt")
                .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39.00", "USD")).build())
                .extension(ShopifyProduct.builder().productType("Shirts").seoTitle("Washed linen shirt").build())
                .build());
    }

    String productType(Product product) {
        return product.extension(ShopifyProduct.class).map(ShopifyProduct::productType).orElse(null);
    }
    // end::shopify-extension[]

    // tag::shopify-graphql[]
    Mono<Shop> shop(Shopify shopify, StoreRef store) {
        // one static factory per root field of the Admin API 2026-10; the selection is typed
        return shopify.admin(store).execute(AdminQueries.shop().select(shop -> shop.name().currencyCode()));
    }
    // end::shopify-graphql[]

    // tag::shopify-rest[]
    Mono<JsonNode> restOrder(Shopify shopify, StoreRef store) {
        // the REST Admin API has no published schema: a path after the API version, and JSON
        return shopify.rest(store).get("/orders/450789469.json", JsonNode.class);
    }
    // end::shopify-rest[]

    // tag::shopify-webhook[]
    /** @return the HTTP status to answer with */
    int receive(Shopify shopify, byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
        VerifiedWebhook webhook;
        try {
            webhook = shopify.webhookVerifier().verify(new WebhookRequest(body, headers, query));   // the bytes as they arrived
        } catch (WebhookVerificationException e) {
            return 401;
        }
        if (webhook.unifiedTopic() == WebhookTopic.ORDER_CREATED) {
            enqueue(webhook.store(), webhook.deliveryId(), webhook.json());   // answer fast; work later
        }
        return 200;
    }
    // end::shopify-webhook[]

    private void enqueue(StoreRef store, String deliveryId, JsonNode payload) {
    }
}
