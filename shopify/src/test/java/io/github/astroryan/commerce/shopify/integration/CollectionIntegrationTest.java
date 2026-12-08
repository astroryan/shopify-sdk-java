package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.model.collection.CollectionInput;
import io.github.astroryan.commerce.shopify.model.collection.CollectionRuleColumn;
import io.github.astroryan.commerce.shopify.model.collection.CollectionRuleSetInput;
import io.github.astroryan.commerce.shopify.model.collection.CollectionSortOrder;
import io.github.astroryan.commerce.shopify.model.common.CountPrecision;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Collections through {@code ShopifyApi.getCollections()} with the configured API version 2026-10:
 * collectionCreate and collectionUpdate take {@code collection}, as they do from 2026-07.
 * {@link CollectionLegacyVersionIntegrationTest} covers a version before 2026-07.
 */
@DisplayName("Collection Integration Tests (2026-10)")
public class CollectionIntegrationTest extends BaseIntegrationTest {

    private static final String COLLECTION_ID = "gid://shopify/Collection/1063001322";

    @Test
    @DisplayName("Should read a collection with productsCount as a Count and enum values added for 2026-10")
    @SuppressWarnings("deprecation")
    void testGetCollection() throws Exception {
        enqueueFixture("admin-graphql/collections/collection.json");

        StepVerifier.create(shopifyApi.getCollections().getCollection(shop, ACCESS_TOKEN, COLLECTION_ID))
            .assertNext(collection -> {
                assertThat(collection.getId().getValue()).isEqualTo(COLLECTION_ID);
                assertThat(collection.getProductsCount().getCount()).isEqualTo(10000);
                assertThat(collection.getProductsCount().getPrecision()).isEqualTo(CountPrecision.AT_LEAST);
                assertThat(collection.getSortOrder()).isEqualTo(CollectionSortOrder.MOST_RELEVANT);
                assertThat(collection.getImage().getWidth()).isEqualTo(1600);
                // ruleSet is deprecated from 2026-07 and still selected
                assertThat(collection.getRuleSet().getRules().get(0).getColumn())
                    .isEqualTo(CollectionRuleColumn.PRODUCT_CATEGORY_ID_WITH_DESCENDANTS);
                assertThat(collection.getPublishedAt()).isNull();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("productsCount { count precision }");
        assertThat(query(body)).doesNotContain("publishedAt");
    }

    @Test
    @DisplayName("Should create a collection with collection: CollectionCreateInput and add its products afterwards")
    void testCreateCollectionWithProducts() throws Exception {
        enqueueFixture("admin-graphql/collections/collection-create.json");
        enqueueFixture("admin-graphql/collections/collection-add-products.json");

        CollectionInput input = new CollectionInput();
        input.setTitle("Winter picks");
        input.setDescriptionHtml("<p>Our favourites for the season</p>");
        input.setSortOrder(CollectionSortOrder.BEST_SELLING);
        input.setProducts(List.of("gid://shopify/Product/20995642", "gid://shopify/Product/108828309"));

        StepVerifier.create(shopifyApi.getCollections().createCollection(shop, ACCESS_TOKEN, input))
            .assertNext(collection -> {
                assertThat(collection.getId().getValue()).isEqualTo(COLLECTION_ID);
                assertThat(collection.getHandle()).isEqualTo("winter-picks");
                assertThat(collection.getSortOrder()).isEqualTo(CollectionSortOrder.BEST_SELLING);
            })
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        JsonNode create = takeAdminGraphQLRequest();
        assertThat(query(create)).contains(
            "mutation collectionCreate($collection: CollectionCreateInput!)", "collectionCreate(collection: $collection)");
        assertThat(query(create)).doesNotContain("$input", "CollectionInput!");
        assertThat(create.path("variables").has("input")).isFalse();
        JsonNode collection = create.path("variables").path("collection");
        assertThat(collection.path("title").asText()).isEqualTo("Winter picks");
        assertThat(collection.path("sortOrder").asText()).isEqualTo("BEST_SELLING");
        // CollectionCreateInput has neither products nor ruleSet
        assertThat(collection.has("products")).isFalse();
        assertThat(collection.has("ruleSet")).isFalse();

        JsonNode addProducts = takeAdminGraphQLRequest();
        assertThat(query(addProducts)).contains("collectionAddProducts(id: $id, productIds: $productIds)");
        assertThat(addProducts.path("variables").path("id").asText()).isEqualTo(COLLECTION_ID);
        assertThat(addProducts.path("variables").path("productIds")).hasSize(2);
        assertThat(addProducts.path("variables").path("productIds").get(1).asText()).isEqualTo("gid://shopify/Product/108828309");
    }

    @Test
    @DisplayName("Should update a collection with collection: CollectionUpdateInput that carries the ID")
    void testUpdateCollection() throws Exception {
        enqueueJson(fixture("admin-graphql/collections/collection-create.json").replace("collectionCreate", "collectionUpdate"));

        CollectionInput input = new CollectionInput();
        input.setTitle("Winter picks");

        StepVerifier.create(shopifyApi.getCollections().updateCollection(shop, ACCESS_TOKEN, COLLECTION_ID, input))
            .assertNext(collection -> assertThat(collection.getTitle()).isEqualTo("Winter picks"))
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation collectionUpdate($collection: CollectionUpdateInput!)", "collectionUpdate(collection: $collection)");
        assertThat(body.path("variables").path("collection").path("id").asText()).isEqualTo(COLLECTION_ID);
        assertThat(body.path("variables").path("collection").path("title").asText()).isEqualTo("Winter picks");
        assertThat(body.path("variables").path("collection").has("ruleSet")).isFalse();
    }

    @Test
    @DisplayName("Should reject a rule set without sending a request: 2026-10 needs collection sources")
    void testCreateSmartCollectionIsRejected() {
        CollectionRuleSetInput ruleSet = new CollectionRuleSetInput();
        ruleSet.setAppliedDisjunctively(false);
        CollectionInput input = new CollectionInput();
        input.setTitle("Smart collection");
        input.setRuleSet(ruleSet);

        StepVerifier.create(shopifyApi.getCollections().createCollection(shop, ACCESS_TOKEN, input))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("rule set"))
            .verify(TIMEOUT);
        StepVerifier.create(shopifyApi.getCollections().updateCollection(shop, ACCESS_TOKEN, COLLECTION_ID, input))
            .expectError(IllegalArgumentException.class)
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isZero();
    }
}
