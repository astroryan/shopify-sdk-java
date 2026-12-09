package io.github.astroryan.commerce.shoplineglobal;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.shoplineglobal.graphql.ShoplineGlobalStorefront;
import io.github.astroryan.commerce.shoplineglobal.storefront.v20260901.HistoryOfStoreCredits;
import io.github.astroryan.commerce.shoplineglobal.storefront.v20260901.Shop;
import io.github.astroryan.commerce.shoplineglobal.storefront.v20260901.StorefrontMutations;
import io.github.astroryan.commerce.shoplineglobal.storefront.v20260901.StorefrontQueries;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The generated Storefront client against a mock server. */
class ShoplineGlobalStorefrontTest extends MockStoreTest {

    @Test
    void aGeneratedQueryIsPostedWithTheStorefrontTokenAndItsResultRead() throws Exception {
        server.enqueue(json(200, "{\"data\":{\"shop\":{\"id\":\"1610418123456\",\"name\":\"Acme\"}}}"));
        ShoplineGlobalStorefront storefront = shoplineGlobal.storefront(STORE, "storefront-token");

        Shop shop = storefront.execute(StorefrontQueries.shop().select(s -> s.id().name())).block(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/storefront/graph/v20260901/graphql.json");
        // The Storefront token of this client, not the store's Admin token: no token is stored at all
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer storefront-token");
        JsonNode sent = runtime.mapper().readTree(request.getBody().readUtf8());
        assertThat(sent.path("query").asText()).isEqualTo("query shop { shop { id name } }");
        assertThat(shop.name()).isEqualTo("Acme");
        assertThat(storefront.store()).isEqualTo(STORE);
    }

    @Test
    void aConnectionIsReadPageByPage() throws Exception {
        server.enqueue(json(200, "{\"data\":{\"storeCreditHistory\":{\"nodes\":[{\"__typename\":\"HistoryOfStoreCredits\"}],"
            + "\"pageInfo\":{\"hasNextPage\":true,\"endCursor\":\"cursor-1\"}}}}"));
        server.enqueue(json(200, "{\"data\":{\"storeCreditHistory\":{\"nodes\":[{\"__typename\":\"HistoryOfStoreCredits\"}],"
            + "\"pageInfo\":{\"hasNextPage\":false,\"endCursor\":null}}}}"));

        List<HistoryOfStoreCredits> all = shoplineGlobal.storefront(STORE, "storefront-token")
            .paginate(StorefrontQueries.storeCreditHistory("customer-token"), 1).collectList().block(TIMEOUT);

        assertThat(all).hasSize(2);
        takeRequest();
        JsonNode second = runtime.mapper().readTree(takeRequest().getBody().readUtf8());
        assertThat(second.path("variables").path("after").asText()).isEqualTo("cursor-1");
        assertThat(second.path("variables").path("first").asInt()).isEqualTo(1);
        assertThat(second.path("variables").path("customerAccessToken").asText()).isEqualTo("customer-token");
    }

    @Test
    void aQueryAnsweredWith502IsSentAgainAndAMutationIsNot() {
        server.enqueue(json(502, "{\"errors\":\"bad gateway\"}"));
        server.enqueue(json(200, "{\"data\":{\"shop\":{\"name\":\"Acme\"}}}"));
        server.enqueue(json(502, "{\"errors\":\"bad gateway\"}"));
        ShoplineGlobalStorefront storefront = shoplineGlobal.storefront(STORE, "storefront-token");

        assertThat(storefront.raw("query { shop { name } }", null).block(TIMEOUT).path("shop").path("name").asText())
            .isEqualTo("Acme");
        assertThat(server.getRequestCount()).isEqualTo(2);

        assertThatThrownBy(() -> storefront.execute(StorefrontMutations.cartCreate()).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> assertThat(e.kind()).isEqualTo(ErrorKind.SERVER));
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void theStorefrontOfAStoreOfAnotherPlatformIsRefused() {
        assertThatThrownBy(() -> shoplineGlobal.storefront(
            io.github.astroryan.commerce.StoreRef.of(io.github.astroryan.commerce.Platform.SHOPLINE_ASIA, "acme"), "t"))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
