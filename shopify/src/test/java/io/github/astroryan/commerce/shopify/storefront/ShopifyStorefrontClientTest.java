package io.github.astroryan.commerce.shopify.storefront;

import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.shopify.MockShopify;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.CartInput;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.Shop;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.StorefrontMutations;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.StorefrontQueries;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The Storefront client on a mock server: its endpoint, its three ways of access and the buyer IP header. */
class ShopifyStorefrontClientTest {

    private static final String SHOP = "{\"data\": {\"shop\": {\"name\": \"Snow Devil\"}}}";

    // No Admin token is stored: the Storefront API does not use it
    private final MockShopify mock = new MockShopify();

    @AfterEach
    void close() {
        mock.close();
    }

    @Test
    void aPublicTokenIsSentInItsHeaderToTheStorefrontEndpoint() {
        mock.enqueueJson(SHOP);

        Shop shop = mock.shopify.storefront(MockShopify.STORE, ShopifyStorefrontAccess.publicToken("public-1"))
            .execute(StorefrontQueries.shop().select(s -> s.name())).block();

        assertThat(shop.name()).isEqualTo("Snow Devil");
        RecordedRequest request = mock.takeRequest();
        assertThat(request.getPath()).isEqualTo("/api/2026-10/graphql.json");
        assertThat(request.getHeader("X-Shopify-Storefront-Access-Token")).isEqualTo("public-1");
        assertThat(request.getHeader("Shopify-Storefront-Private-Token")).isNull();
        assertThat(request.getHeader("X-Shopify-Access-Token")).isNull();
        assertThat(request.getBody().readUtf8()).isEqualTo("{\"query\":\"query shop { shop { name } }\",\"variables\":{}}");
    }

    @Test
    void aPrivateTokenIsSentWithTheBuyersIpWhenOneIsGiven() {
        mock.enqueueJson(SHOP);
        mock.enqueueJson(SHOP);
        ShopifyStorefrontClient server = mock.shopify.storefront(MockShopify.STORE, ShopifyStorefrontAccess.privateToken("private-1"));

        server.execute(StorefrontQueries.shop()).block();
        server.withBuyerIp("203.0.113.7").execute(StorefrontQueries.shop()).block();

        RecordedRequest withoutBuyer = mock.takeRequest();
        assertThat(withoutBuyer.getHeader("Shopify-Storefront-Private-Token")).isEqualTo("private-1");
        assertThat(withoutBuyer.getHeader("Shopify-Storefront-Buyer-IP")).isNull();
        RecordedRequest forBuyer = mock.takeRequest();
        assertThat(forBuyer.getHeader("Shopify-Storefront-Private-Token")).isEqualTo("private-1");
        assertThat(forBuyer.getHeader("Shopify-Storefront-Buyer-IP")).isEqualTo("203.0.113.7");
        assertThat(forBuyer.getHeader("X-Shopify-Storefront-Access-Token")).isNull();
    }

    @Test
    void tokenlessAccessSendsNoToken() {
        mock.enqueueJson(SHOP);

        mock.shopify.storefront(MockShopify.STORE, ShopifyStorefrontAccess.tokenless()).raw("query { shop { name } }", null).block();

        RecordedRequest request = mock.takeRequest();
        assertThat(request.getHeader("X-Shopify-Storefront-Access-Token")).isNull();
        assertThat(request.getHeader("Shopify-Storefront-Private-Token")).isNull();
    }

    @Test
    void userErrorsOfAStorefrontMutationAreThrown() {
        mock.enqueueJson("{\"data\": {\"cartCreate\": {\"cart\": null, \"userErrors\": "
            + "[{\"field\": [\"input\", \"lines\", \"0\", \"quantity\"], \"message\": \"Quantity must be positive\", \"code\": \"INVALID\"}]}}}");

        assertThatThrownBy(() -> mock.shopify.storefront(MockShopify.STORE, ShopifyStorefrontAccess.publicToken("public-1"))
            .execute(StorefrontMutations.cartCreate().input(CartInput.builder().build())).block())
            .isInstanceOfSatisfying(ValidationException.class, failure -> {
                assertThat(failure.fieldErrors().get(0).field()).isEqualTo("input.lines.0.quantity");
                assertThat(failure.platformCode()).isEqualTo("INVALID");
            });
    }
}
