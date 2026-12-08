package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.metafield.Metafield;
import io.github.astroryan.commerce.shopify.model.metafield.MetafieldType;
import io.github.astroryan.commerce.shopify.service.metafield.MetafieldService.MetafieldInput;
import io.github.astroryan.commerce.shopify.service.metafield.MetafieldService.MetafieldUpdateRequest;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Metafields through {@code ShopifyApi.getMetafields()} against the mock server:
 * metafieldsSet, metafieldsDelete, the HasMetafields query and the REST update.
 */
@DisplayName("Metafield Integration Tests")
public class MetafieldIntegrationTest extends BaseIntegrationTest {

    private static final String PRODUCT_ID = "gid://shopify/Product/108828309";

    @Test
    @DisplayName("Should read the metafields of an owner as nodes, with the type in Shopify's lowercase form")
    void testGetMetafields() throws Exception {
        enqueueFixture("admin-graphql/metafields/metafields.json");

        StepVerifier.create(shopifyApi.getMetafields().getMetafields(shop, ACCESS_TOKEN, PRODUCT_ID, "custom", 3, null))
            .assertNext(metafields -> {
                assertThat(metafields).hasSize(3);
                Metafield text = metafields.get(0);
                assertThat(text.getId()).isEqualTo("gid://shopify/Metafield/1069228961");
                assertThat(text.getNamespace()).isEqualTo("custom");
                assertThat(text.getKey()).isEqualTo("care_guide");
                assertThat(text.getValue()).isEqualTo("Wax before first use");
                assertThat(text.getType()).isEqualTo(MetafieldType.SINGLE_LINE_TEXT_FIELD);
                // GraphQL names are read into the REST-shaped DTO
                assertThat(text.getCreatedAt()).hasToString("2026-10-05T08:00:00Z");
                assertThat(text.getUpdatedAt()).hasToString("2026-11-01T08:00:00Z");
                // A list type, added to MetafieldType for this API version
                assertThat(metafields.get(1).getType()).isEqualTo(MetafieldType.LIST_PRODUCT_REFERENCE);
                // A type this SDK does not know is read as null and does not fail the response
                assertThat(metafields.get(2).getType()).isNull();
                assertThat(metafields.get(2).getKey()).isEqualTo("future");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "node(id: $owner) { ... on HasMetafields { metafields(first: $first, after: $after, namespace: $namespace)");
        JsonNode variables = body.path("variables");
        assertThat(variables.path("owner").asText()).isEqualTo(PRODUCT_ID);
        assertThat(variables.path("namespace").asText()).isEqualTo("custom");
        assertThat(variables.path("first").asInt()).isEqualTo(3);
        assertThat(variables.has("after")).isFalse();
    }

    @Test
    @DisplayName("Should set metafields with the lowercase type and without description")
    @SuppressWarnings("deprecation")
    void testCreateMetafields() throws Exception {
        enqueueFixture("admin-graphql/metafields/metafields-set.json");

        List<MetafieldInput> inputs = List.of(
            MetafieldInput.builder().ownerId(PRODUCT_ID).namespace("custom").key("care_guide")
                .value("Wax before first use").type(MetafieldType.SINGLE_LINE_TEXT_FIELD)
                .description("not a field of MetafieldsSetInput").build(),
            MetafieldInput.builder().ownerId(PRODUCT_ID).namespace("custom").key("weight_limit")
                .value("{\"value\":90.0,\"unit\":\"KILOGRAMS\"}").type(MetafieldType.WEIGHT).build());

        StepVerifier.create(shopifyApi.getMetafields().createMetafields(shop, ACCESS_TOKEN, inputs))
            .assertNext(metafields -> {
                assertThat(metafields).hasSize(2);
                assertThat(metafields.get(0).getType()).isEqualTo(MetafieldType.SINGLE_LINE_TEXT_FIELD);
                assertThat(metafields.get(1).getType()).isEqualTo(MetafieldType.WEIGHT);
                assertThat(metafields.get(1).getKey()).isEqualTo("weight_limit");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("$metafields: [MetafieldsSetInput!]!", "metafieldsSet(metafields: $metafields)");
        JsonNode sent = body.path("variables").path("metafields");
        assertThat(sent).hasSize(2);
        assertThat(sent.get(0).path("ownerId").asText()).isEqualTo(PRODUCT_ID);
        assertThat(sent.get(0).path("namespace").asText()).isEqualTo("custom");
        assertThat(sent.get(0).path("key").asText()).isEqualTo("care_guide");
        // Shopify's form of the type, not the Java constant name
        assertThat(sent.get(0).path("type").asText()).isEqualTo("single_line_text_field");
        assertThat(sent.get(1).path("type").asText()).isEqualTo("weight");
        assertThat(sent.get(0).has("description")).isFalse();
    }

    @Test
    @DisplayName("Should report userErrors of metafieldsSet as ShopifyApiException")
    void testCreateMetafieldsUserErrors() {
        enqueueFixture("admin-graphql/metafields/metafields-set-user-errors.json");

        List<MetafieldInput> inputs = List.of(MetafieldInput.builder().ownerId(PRODUCT_ID).namespace("custom").key("care_guide")
            .value("two\nlines").type(MetafieldType.SINGLE_LINE_TEXT_FIELD).build());

        StepVerifier.create(shopifyApi.getMetafields().createMetafields(shop, ACCESS_TOKEN, inputs))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("Value must be a single line text string."))
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should delete a metafield with metafieldsDelete by owner, namespace and key")
    void testDeleteMetafield() throws Exception {
        enqueueFixture("admin-graphql/metafields/metafields-delete.json");

        StepVerifier.create(shopifyApi.getMetafields().deleteMetafield(shop, ACCESS_TOKEN, PRODUCT_ID, "custom", "care_guide"))
            .expectNext(true)
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("mutation metafieldsDelete($metafields: [MetafieldIdentifierInput!]!)",
            "metafieldsDelete(metafields: $metafields) { deletedMetafields { ownerId namespace key }");
        // metafieldDelete(input:) no longer exists
        assertThat(query(body)).doesNotContain("metafieldDelete(", "deletedId");
        JsonNode identifier = body.path("variables").path("metafields").get(0);
        assertThat(identifier.path("ownerId").asText()).isEqualTo(PRODUCT_ID);
        assertThat(identifier.path("namespace").asText()).isEqualTo("custom");
        assertThat(identifier.path("key").asText()).isEqualTo("care_guide");
    }

    @Test
    @DisplayName("Deprecated deleteMetafield by ID should read the identifier, then delete")
    @SuppressWarnings("deprecation")
    void testDeprecatedDeleteMetafieldById() throws Exception {
        enqueueFixture("admin-graphql/metafields/metafield-identifier.json");
        enqueueFixture("admin-graphql/metafields/metafields-delete.json");

        StepVerifier.create(shopifyApi.getMetafields().deleteMetafield(shop, ACCESS_TOKEN, "gid://shopify/Metafield/1069228961"))
            .expectNext("gid://shopify/Metafield/1069228961")
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        JsonNode lookup = takeAdminGraphQLRequest();
        assertThat(query(lookup)).contains("node(id: $id) { ... on Metafield { namespace key owner { ... on Node { id } } } }");
        assertThat(lookup.path("variables").path("id").asText()).isEqualTo("gid://shopify/Metafield/1069228961");

        JsonNode delete = takeAdminGraphQLRequest();
        assertThat(query(delete)).contains("metafieldsDelete(metafields: $metafields)");
        JsonNode identifier = delete.path("variables").path("metafields").get(0);
        assertThat(identifier.path("ownerId").asText()).isEqualTo(PRODUCT_ID);
        assertThat(identifier.path("namespace").asText()).isEqualTo("custom");
        assertThat(identifier.path("key").asText()).isEqualTo("care_guide");
    }

    @Test
    @DisplayName("Should update a REST metafield with PUT at the configured version")
    void testRestUpdateMetafield() throws Exception {
        enqueueFixture("rest/metafield.json");

        MetafieldUpdateRequest update = MetafieldUpdateRequest.builder().value("app_key_value").type("single_line_text_field").build();

        StepVerifier.create(shopifyApi.getMetafields().updateMetafieldRest(shop, ACCESS_TOKEN, "721389482", update))
            .assertNext(metafield -> {
                assertThat(metafield.getId()).isEqualTo("721389482");
                assertThat(metafield.getValue()).isEqualTo("app_key_value");
                assertThat(metafield.getType()).isEqualTo(MetafieldType.SINGLE_LINE_TEXT_FIELD);
                assertThat(metafield.getOwnerResource()).isEqualTo("shop");
                assertThat(metafield.getOwnerId()).isEqualTo("548380009");
                assertThat(metafield.getCreatedAt()).hasToString("2026-10-01T16:00:00Z");
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("PUT");
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/metafields/721389482.json");
        assertThat(json(request).path("metafield").path("value").asText()).isEqualTo("app_key_value");
    }
}
