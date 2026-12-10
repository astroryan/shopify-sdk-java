package io.github.astroryan.commerce.shopify.admin;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.shopify.MockShopify;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryAdjustQuantitiesInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.Product;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductCreateInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductStatus;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/** The Admin client on a mock server: the generated operations through the real pipeline of the core. */
class ShopifyAdminClientTest {

    private static final String PRODUCT_ID = "gid://shopify/Product/108828309";
    private static final String TOKEN_RESPONSE = """
        {"access_token": "access-2", "scope": "read_products,write_products", "expires_in": 3600,
         "refresh_token": "refresh-2", "refresh_token_expires_in": 7776000}""";

    private final MockShopify mock = new MockShopify().withToken("access-1");
    private final ShopifyAdminClient admin = mock.shopify.admin(MockShopify.STORE);

    @AfterEach
    void close() {
        mock.close();
    }

    @Test
    void aQueryIsSentWithTheStoresTokenAndReadIntoTheGeneratedType() {
        mock.enqueueFixture("admin-graphql/products/product.json");

        Product product = admin.execute(AdminQueries.product(PRODUCT_ID)
            .select(p -> p.id().title().status().seo(seo -> seo.title()))).block();

        assertThat(product.title()).isEqualTo("Draft");
        assertThat(product.status()).isEqualTo(ProductStatus.UNLISTED);
        assertThat(product.seo().title()).isEqualTo("Draft snowboard");
        assertThat(product.createdAt().toInstant()).isEqualTo(Instant.parse("2026-09-12T08:15:30Z"));
        RecordedRequest request = mock.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/graphql.json");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo("access-1");
        assertThat(request.getBody().readUtf8()).isEqualTo("{\"query\":\"query product($id: ID!) { product(id: $id) "
            + "{ id title status seo { title } } }\",\"variables\":{\"id\":\"" + PRODUCT_ID + "\"}}");
    }

    @Test
    void aResourceThatDoesNotExistCompletesEmpty() {
        mock.enqueueJson("{\"data\": {\"product\": null}}");

        assertThat(admin.execute(AdminQueries.product(PRODUCT_ID)).block()).isNull();
    }

    @Test
    void userErrorsOfAMutationAreSelectedAndThrown() {
        mock.enqueueFixture("admin-graphql/products/product-create-user-errors.json");

        ValidationException failure = catchThrowableOfType(ValidationException.class, () -> admin.execute(
            AdminMutations.productCreate().product(ProductCreateInput.builder().build())
                .select(payload -> payload.product(p -> p.id()))).block());

        assertThat(failure.kind()).isEqualTo(ErrorKind.VALIDATION);
        assertThat(failure.store()).isEqualTo(MockShopify.STORE);
        assertThat(failure.fieldErrors()).containsExactly(new FieldError("title", "Title can't be blank", null));
        assertThat(failure).hasMessageContaining("productCreate").hasMessageContaining("Title can't be blank");
        assertThat(mock.takeJson().path("query").asText()).isEqualTo("mutation productCreate($product: ProductCreateInput) "
            + "{ productCreate(product: $product) { product { id } userErrors { field message } } }");
    }

    @Test
    void aSelectionOverTheCostLimitIsRefusedBeforeAnythingIsSent() {
        assertThatThrownBy(() -> admin.execute(AdminQueries.products().first(250)
            .select(p -> p.id().variants(50, v -> v.id()))).block())
            .isInstanceOf(ValidationException.class)
            .hasMessageContaining("estimated cost of 13252 points is above the limit of 1000");
        assertThatThrownBy(() -> admin.execute(AdminQueries.products()).block())
            .isInstanceOf(ValidationException.class).hasMessageContaining("set first(..), or use paginate");

        assertThat(mock.server.getRequestCount()).isZero();
    }

    @Test
    void paginateFollowsTheCursorUntilTheLastPage() {
        mock.enqueueJson("{\"data\": {\"products\": {\"nodes\": [{\"id\": \"1\"}, {\"id\": \"2\"}], \"pageInfo\": {\"hasNextPage\": true, \"endCursor\": \"cursor-1\"}}}}");
        mock.enqueueJson("{\"data\": {\"products\": {\"nodes\": [{\"id\": \"3\"}], \"pageInfo\": {\"hasNextPage\": false, \"endCursor\": \"cursor-2\"}}}}");

        List<String> ids = admin.paginate(AdminQueries.products().query("status:active").select(p -> p.id()), 2)
            .map(Product::id).collectList().block();

        assertThat(ids).containsExactly("1", "2", "3");
        JsonNode first = mock.takeJson();
        assertThat(first.path("query").asText()).isEqualTo("query products($query: String, $first: Int, $after: String) "
            + "{ products(query: $query, first: $first, after: $after) { nodes { id } pageInfo { hasNextPage endCursor } } }");
        assertThat(first.path("variables").toString()).isEqualTo("{\"query\":\"status:active\",\"first\":2,\"after\":null}");
        assertThat(mock.takeJson().path("variables").path("after").asText()).isEqualTo("cursor-1");
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void aThrottledResponseIsSentAgain() {
        // HTTP 200 with the code THROTTLED: 100 points asked, 60 there, 100 restored per second
        mock.enqueueFixture("admin-graphql/errors/throttled.json");
        mock.enqueueFixture("admin-graphql/products/product.json");
        long start = System.nanoTime();

        Product product = admin.execute(AdminQueries.product(PRODUCT_ID)).block();

        assertThat(product.title()).isEqualTo("Draft");
        // The description: this number was 3 in one full build of 2026-12-09, and nothing recorded what the third request was
        assertThat(mock.server.getRequestCount()).as(() -> "the requests that arrived:" + mock.describeRecordedRequests()).isEqualTo(2);
        assertThat(System.nanoTime() - start).isGreaterThanOrEqualTo(400_000_000L);
    }

    @Test
    void aMutationAnsweredWith502IsSentOnceAndWithAnIdempotencyKeyAgain() {
        mock.enqueue(502, "");
        CommerceException failure = catchThrowableOfType(CommerceException.class,
            () -> admin.execute(AdminMutations.productCreate().product(ProductCreateInput.builder().title("Board").build())).block());
        assertThat(failure.kind()).isEqualTo(ErrorKind.SERVER);
        assertThat(failure.httpStatus()).isEqualTo(502);
        assertThat(mock.server.getRequestCount()).isEqualTo(1);
        mock.takeRequest();

        mock.enqueue(502, "");
        mock.enqueueJson("{\"data\": {\"inventoryAdjustQuantities\": {\"userErrors\": []}}}");
        admin.execute(AdminMutations.inventoryAdjustQuantities(InventoryAdjustQuantitiesInput.builder().build())
            .idempotent("key-1")).block();

        assertThat(mock.server.getRequestCount()).isEqualTo(3);
        String sent = mock.takeRequest().getBody().readUtf8();
        assertThat(sent).contains("@idempotent(key: $idempotencyKey)").contains("\"idempotencyKey\":\"key-1\"");
        assertThat(mock.takeRequest().getBody().readUtf8()).isEqualTo(sent);
    }

    @Test
    void a401IsAnsweredWithOneRefreshAndOneResend() {
        mock.withToken(new StoreToken("access-1", Instant.now().plusSeconds(3000), "refresh-1", Instant.now().plusSeconds(86400), Set.of()));
        mock.enqueue(401, "{\"errors\": \"[API] Invalid API key or access token (unrecognized login or wrong password)\"}");
        mock.enqueueJson(TOKEN_RESPONSE);
        mock.enqueueFixture("admin-graphql/products/product.json");

        Product product = admin.execute(AdminQueries.product(PRODUCT_ID)).block();

        assertThat(product.title()).isEqualTo("Draft");
        assertThat(mock.takeRequest().getHeader("X-Shopify-Access-Token")).isEqualTo("access-1");
        RecordedRequest refresh = mock.takeRequest();
        assertThat(refresh.getPath()).isEqualTo("/admin/oauth/access_token");
        assertThat(refresh.getBody().readUtf8()).contains("grant_type=refresh_token").contains("refresh_token=refresh-1");
        assertThat(mock.takeRequest().getHeader("X-Shopify-Access-Token")).isEqualTo("access-2");
        assertThat(mock.storedToken().refreshToken()).isEqualTo("refresh-2");
        assertThat(mock.server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void aTokenAboutToExpireIsRefreshedBeforeTheCall() {
        mock.withToken(new StoreToken("access-1", Instant.now().plusSeconds(60), "refresh-1", null, Set.of()));
        mock.enqueueJson(TOKEN_RESPONSE);
        mock.enqueueFixture("admin-graphql/products/product.json");

        admin.execute(AdminQueries.product(PRODUCT_ID)).block();

        assertThat(mock.takeRequest().getPath()).isEqualTo("/admin/oauth/access_token");
        assertThat(mock.takeRequest().getHeader("X-Shopify-Access-Token")).isEqualTo("access-2");
    }

    @Test
    void aStoreThatIsNoShopDomainIsRefusedBeforeAnyRequest() {
        for (String domain : new String[] {"evil.example.com", "snowdevil.myshopify.com.evil.example", "snowdevil.myshopify.com/admin", ""}) {
            assertThatThrownBy(() -> mock.shopify.admin(StoreRef.of(Platform.SHOPIFY, domain)))
                .as(domain).isInstanceOf(IllegalArgumentException.class);
            assertThatThrownBy(() -> mock.shopify.auth().authorizationUrl(StoreRef.of(Platform.SHOPIFY, domain), "nonce-1"))
                .as(domain).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(mock.server.getRequestCount()).isZero();
    }

    @Test
    void consecutiveRequestsReuseTheConnection() {
        mock.enqueueFixture("admin-graphql/products/product.json");
        admin.execute(AdminQueries.product(PRODUCT_ID)).block();
        // the number of a request on its connection
        assertThat(mock.takeRequest().getSequenceNumber()).isZero();

        // The connection is back in the pool a moment after block() has returned (the transport's test
        // reusesConnection says why), so a request sent at once can open a second one: a following request
        // must arrive on a connection that was used before.
        org.awaitility.Awaitility.await().atMost(java.time.Duration.ofSeconds(5)).untilAsserted(() -> {
            mock.enqueueFixture("admin-graphql/products/product.json");
            admin.execute(AdminQueries.product(PRODUCT_ID)).block();
            assertThat(mock.takeRequest().getSequenceNumber()).isPositive();
        });
    }

    @Test
    void rawSendsAnyDocumentAndReturnsItsData() {
        mock.enqueueJson("{\"data\": {\"shop\": {\"name\": \"Snow Devil\"}}}");

        JsonNode data = admin.raw("query { shop { name } }", Map.of()).block();

        assertThat(data.path("shop").path("name").asText()).isEqualTo("Snow Devil");
        assertThat(mock.takeJson().path("query").asText()).isEqualTo("query { shop { name } }");
    }
}
