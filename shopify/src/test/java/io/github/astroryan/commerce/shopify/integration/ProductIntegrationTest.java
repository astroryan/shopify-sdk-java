package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.common.CountPrecision;
import io.github.astroryan.commerce.shopify.model.product.Product;
import io.github.astroryan.commerce.shopify.model.product.ProductConnection;
import io.github.astroryan.commerce.shopify.model.product.ProductStatus;
import io.github.astroryan.commerce.shopify.service.product.ProductInput;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Products through {@code ShopifyApi.getProducts()} against the mock server:
 * the 2026-10 request shapes, the response DTOs and cursor pagination.
 */
@DisplayName("Product Integration Tests")
public class ProductIntegrationTest extends BaseIntegrationTest {

    private static final String PRODUCT_ID = "gid://shopify/Product/108828309";

    @Test
    @DisplayName("Should read a product in the 2026-10 shape, with new and deprecated fields")
    void testGetProduct() throws Exception {
        enqueueFixture("admin-graphql/products/product.json");

        StepVerifier.create(shopifyApi.getProducts().getProduct(shop, ACCESS_TOKEN, PRODUCT_ID))
            .assertNext(product -> {
                assertThat(product.getId().getValue()).isEqualTo(PRODUCT_ID);
                assertThat(product.getTitle()).isEqualTo("Draft");
                // UNLISTED was added to ProductStatus for this API version
                assertThat(product.getStatus()).isEqualTo(ProductStatus.UNLISTED);
                // New field next to the deprecated one it replaces
                assertThat(product.getVariantsCount().getCount()).isEqualTo(3);
                assertThat(product.getVariantsCount().getPrecision()).isEqualTo(CountPrecision.EXACT);
                assertThat(product.getTotalVariants()).isEqualTo(3);
                assertThat(product.getDescriptionHtml().getValue()).contains("<strong>winter</strong>");
                assertThat(product.getTags()).containsExactly("wooden", "winter");
                assertThat(product.getPublishedAt()).isNull();
                assertThat(product.getSeo().getTitle()).isEqualTo("Draft snowboard");
                assertThat(product.getOnlineStorePreviewUrl()).endsWith("/products/draft");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("product(id: $id)", "variantsCount { count precision }", "totalVariants");
        assertThat(body.path("variables").path("id").asText()).isEqualTo(PRODUCT_ID);
    }

    @Test
    @DisplayName("Should page through products with the cursor of the previous page")
    void testProductPagination() throws Exception {
        enqueueFixture("admin-graphql/products/products-page-1.json");
        enqueueFixture("admin-graphql/products/products-page-2.json");

        ProductConnection firstPage = shopifyApi.getProducts()
            .getProducts(shop, ACCESS_TOKEN, 2, null, "vendor:Arbor OR vendor:Burton")
            .block(TIMEOUT);

        assertThat(firstPage.getEdges()).extracting(edge -> edge.getNode().getTitle()).containsExactly("Element", "Draft");
        assertThat(firstPage.getEdges().get(1).getCursor()).isEqualTo("eyJsYXN0X2lkIjoxMDg4MjgzMDl9");
        assertThat(firstPage.getPageInfo().getHasNextPage()).isTrue();
        assertThat(firstPage.getPageInfo().getEndCursor()).isEqualTo("eyJsYXN0X2lkIjoxMDg4MjgzMDl9");

        ProductConnection secondPage = shopifyApi.getProducts()
            .getProducts(shop, ACCESS_TOKEN, 2, firstPage.getPageInfo().getEndCursor(), "vendor:Arbor OR vendor:Burton")
            .block(TIMEOUT);

        assertThat(secondPage.getEdges()).extracting(edge -> edge.getNode().getTitle()).containsExactly("Boots");
        assertThat(secondPage.getPageInfo().getHasNextPage()).isFalse();
        assertThat(secondPage.getPageInfo().getHasPreviousPage()).isTrue();

        // The first request has no cursor; the second sends the end cursor of the first page
        JsonNode firstRequest = takeAdminGraphQLRequest();
        assertThat(query(firstRequest)).contains("products(first: $first, after: $after, query: $query)", "pageInfo { hasNextPage hasPreviousPage startCursor endCursor }");
        assertThat(firstRequest.path("variables").path("first").asInt()).isEqualTo(2);
        assertThat(firstRequest.path("variables").has("after")).isFalse();
        assertThat(firstRequest.path("variables").path("query").asText()).isEqualTo("vendor:Arbor OR vendor:Burton");

        JsonNode secondRequest = takeAdminGraphQLRequest();
        assertThat(secondRequest.path("variables").path("after").asText()).isEqualTo("eyJsYXN0X2lkIjoxMDg4MjgzMDl9");
        assertThat(secondRequest.path("variables").path("first").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should create a product with product: ProductCreateInput")
    void testCreateProduct() throws Exception {
        enqueueFixture("admin-graphql/products/product-create.json");

        ProductInput input = ProductInput.builder()
            .title("Cool socks")
            .descriptionHtml("<p>Warm and cool</p>")
            .description("not a field of ProductCreateInput")
            .productType("Socks")
            .vendor("Sockmaker")
            .tags(List.of("cotton"))
            .status(ProductStatus.DRAFT)
            .giftCard(false)
            .collectionsToLeave(List.of("gid://shopify/Collection/1"))
            .build();

        StepVerifier.create(shopifyApi.getProducts().createProduct(shop, ACCESS_TOKEN, input))
            .assertNext(product -> {
                assertThat(product.getId().getValue()).isEqualTo("gid://shopify/Product/1072482054");
                assertThat(product.getStatus()).isEqualTo(ProductStatus.DRAFT);
                assertThat(product.getVariantsCount().getCount()).isEqualTo(1);
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation productCreate($product: ProductCreateInput!)", "productCreate(product: $product)");
        assertThat(query(body)).doesNotContain("$input", "ProductInput!");

        JsonNode product = body.path("variables").path("product");
        assertThat(body.path("variables").has("input")).isFalse();
        assertThat(product.path("title").asText()).isEqualTo("Cool socks");
        assertThat(product.path("descriptionHtml").asText()).isEqualTo("<p>Warm and cool</p>");
        assertThat(product.path("status").asText()).isEqualTo("DRAFT");
        assertThat(product.path("giftCard").asBoolean(true)).isFalse();
        assertThat(product.path("tags").get(0).asText()).isEqualTo("cotton");
        // Not fields of ProductCreateInput, and fields that were not set are not sent as null
        assertThat(product.has("description")).isFalse();
        assertThat(product.has("collectionsToLeave")).isFalse();
        assertThat(product.has("handle")).isFalse();
        assertThat(product.has("seo")).isFalse();
    }

    @Test
    @DisplayName("Should update a product with product: ProductUpdateInput that carries the ID")
    void testUpdateProduct() throws Exception {
        enqueueFixture("admin-graphql/products/product-update.json");

        ProductInput input = ProductInput.builder()
            .title("Cooler socks")
            .status(ProductStatus.ACTIVE)
            .giftCard(false)
            .build();

        StepVerifier.create(shopifyApi.getProducts().updateProduct(shop, ACCESS_TOKEN, "gid://shopify/Product/1072482054", input))
            .assertNext(product -> {
                assertThat(product.getTitle()).isEqualTo("Cooler socks");
                assertThat(product.getStatus()).isEqualTo(ProductStatus.ACTIVE);
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation productUpdate($product: ProductUpdateInput!)", "productUpdate(product: $product)");

        JsonNode product = body.path("variables").path("product");
        assertThat(product.path("id").asText()).isEqualTo("gid://shopify/Product/1072482054");
        assertThat(product.path("title").asText()).isEqualTo("Cooler socks");
        // ProductUpdateInput has no giftCard
        assertThat(product.has("giftCard")).isFalse();
        assertThat(product.has("description")).isFalse();
    }

    @Test
    @DisplayName("Should report userErrors of productCreate as ShopifyApiException")
    void testCreateProductUserErrors() {
        enqueueFixture("admin-graphql/products/product-create-user-errors.json");

        StepVerifier.create(shopifyApi.getProducts().createProduct(shop, ACCESS_TOKEN, ProductInput.builder().build()))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("Title can't be blank"))
            .verify(TIMEOUT);

        // A user error is final: the mutation is not sent again
        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should delete a product")
    void testDeleteProduct() throws Exception {
        enqueueJson("{\"data\":{\"productDelete\":{\"deletedProductId\":\"" + PRODUCT_ID + "\",\"userErrors\":[]}}}");

        StepVerifier.create(shopifyApi.getProducts().deleteProduct(shop, ACCESS_TOKEN, PRODUCT_ID))
            .expectNext(true)
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("productDelete(input: $input)");
        assertThat(body.path("variables").path("input").path("id").asText()).isEqualTo(PRODUCT_ID);
    }
}
