package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.model.collection.CollectionInput;
import io.github.astroryan.commerce.shopify.model.collection.CollectionRuleSetInput;
import io.github.astroryan.commerce.shopify.model.collection.CollectionSortOrder;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.TestPropertySource;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Collections with the configured API version 2026-04, the last version in which collectionCreate
 * and collectionUpdate take {@code input: CollectionInput!}. Also shows that every URL follows
 * the configured version, not {@code ApiVersion.LATEST}.
 */
@TestPropertySource(properties = "shopify.api-version=2026-04")
@DisplayName("Collection Integration Tests (2026-04)")
public class CollectionLegacyVersionIntegrationTest extends BaseIntegrationTest {

    private static final String LEGACY_GRAPHQL_PATH = "/admin/api/2026-04/graphql.json";
    private static final String COLLECTION_ID = "gid://shopify/Collection/1063001322";

    private JsonNode takeLegacyGraphQLRequest() throws Exception {
        RecordedRequest request = takeRequest();
        assertThat(request.getPath()).isEqualTo(LEGACY_GRAPHQL_PATH);
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo(ACCESS_TOKEN);
        return json(request);
    }

    @Test
    @DisplayName("Should create a collection with input: CollectionInput, products and rule set included")
    void testCreateCollectionWithInput() throws Exception {
        assertThat(shopifyApi.getConfig().getApiVersion()).isEqualTo(ApiVersion.APRIL_26);
        enqueueFixture("admin-graphql/collections/collection-create.json");

        CollectionRuleSetInput ruleSet = new CollectionRuleSetInput();
        ruleSet.setAppliedDisjunctively(false);
        CollectionInput input = new CollectionInput();
        input.setTitle("Winter picks");
        input.setSortOrder(CollectionSortOrder.BEST_SELLING);
        input.setProducts(List.of("gid://shopify/Product/20995642"));
        input.setRuleSet(ruleSet);

        StepVerifier.create(shopifyApi.getCollections().createCollection(shop, ACCESS_TOKEN, input))
            .assertNext(collection -> assertThat(collection.getId().getValue()).isEqualTo(COLLECTION_ID))
            .expectComplete()
            .verify(TIMEOUT);

        // One request: the old input carries the products itself
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
        JsonNode body = takeLegacyGraphQLRequest();
        assertThat(query(body)).contains("mutation collectionCreate($input: CollectionInput!)", "collectionCreate(input: $input)");
        assertThat(query(body)).doesNotContain("CollectionCreateInput", "$collection");
        assertThat(body.path("variables").has("collection")).isFalse();
        JsonNode sent = body.path("variables").path("input");
        assertThat(sent.path("title").asText()).isEqualTo("Winter picks");
        assertThat(sent.path("products").get(0).asText()).isEqualTo("gid://shopify/Product/20995642");
        assertThat(sent.path("ruleSet").path("appliedDisjunctively").asBoolean(true)).isFalse();
    }

    @Test
    @DisplayName("Should update a collection with input: CollectionInput that carries the ID")
    void testUpdateCollectionWithInput() throws Exception {
        enqueueJson(fixture("admin-graphql/collections/collection-create.json").replace("collectionCreate", "collectionUpdate"));

        CollectionInput input = new CollectionInput();
        input.setTitle("Winter picks");

        StepVerifier.create(shopifyApi.getCollections().updateCollection(shop, ACCESS_TOKEN, COLLECTION_ID, input))
            .assertNext(collection -> assertThat(collection.getTitle()).isEqualTo("Winter picks"))
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeLegacyGraphQLRequest();
        assertThat(query(body)).contains("mutation collectionUpdate($input: CollectionInput!)", "collectionUpdate(input: $input)");
        assertThat(body.path("variables").path("input").path("id").asText()).isEqualTo(COLLECTION_ID);
    }

    @Test
    @DisplayName("Should send REST and Storefront requests to the configured version too")
    void testOtherClientsFollowConfiguredVersion() throws Exception {
        enqueueJson("{\"locations\":[]}");
        enqueueJson("{\"data\":{\"shop\":{\"name\":\"Snowdevil\"}}}");

        shopifyApi.getLocations().getLocations(shop, ACCESS_TOKEN).block(TIMEOUT);
        shopifyApi.getStorefrontGraphQLClient().query(shop, "test-storefront-token", "{ shop { name } }", java.util.Map.of()).block(TIMEOUT);

        assertThat(takeRequest().getPath()).isEqualTo("/admin/api/2026-04/locations.json");
        assertThat(takeRequest().getPath()).isEqualTo("/api/2026-04/graphql.json");
    }
}
