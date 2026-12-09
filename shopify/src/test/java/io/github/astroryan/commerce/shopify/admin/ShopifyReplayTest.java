package io.github.astroryan.commerce.shopify.admin;

import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.shopify.MockShopify;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.CurrencyCode;
import io.github.astroryan.commerce.shopify.admin.v2026_10.InventoryAdjustQuantitiesInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.MoneyInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ProductCreateInput;
import io.github.astroryan.commerce.shopify.storefront.ShopifyStorefrontAccess;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.CartInput;
import io.github.astroryan.commerce.shopify.storefront.v2026_10.StorefrontMutations;
import okhttp3.mockwebserver.MockResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * When a request to Shopify is sent again and when it is not (review finding 1), and how long the
 * client waits before it does. The rule is the core's; these tests hold it on Shopify's responses.
 */
class ShopifyReplayTest {

    private static final String PRODUCT_ID = "gid://shopify/Product/108828309";
    private static final String CREATED = "{\"data\": {\"productCreate\": {\"product\": {\"id\": \"" + PRODUCT_ID + "\"}, \"userErrors\": []}}}";

    private final MockShopify mock = new MockShopify().withToken("access-1");
    private final ShopifyAdminClient admin = mock.shopify.admin(MockShopify.STORE);

    @AfterEach
    void close() {
        mock.close();
    }

    private static AdminMutations.ProductCreateMutation productCreate() {
        return AdminMutations.productCreate().product(ProductCreateInput.builder().title("Board").build())
            .select(payload -> payload.product(p -> p.id()));
    }

    private static long millisSince(long start) {
        return (System.nanoTime() - start) / 1_000_000;
    }

    @Test
    void aMutationIsSentAgainAfterA429AndAfterTheWaitOfRetryAfter() {
        // Shopify did not process a request it answers with 429
        mock.server.enqueue(new MockResponse().setResponseCode(429).setHeader("Retry-After", "0.5"));
        mock.enqueueJson(CREATED);
        long start = System.nanoTime();

        assertThat(admin.execute(productCreate()).block().product().id()).isEqualTo(PRODUCT_ID);

        assertThat(millisSince(start)).isGreaterThanOrEqualTo(450);
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
        assertThat(mock.takeRequest().getBody().readUtf8()).isEqualTo(mock.takeRequest().getBody().readUtf8());
    }

    @Test
    void a429WithoutRetryAfterIsSentAgainOneSecondLater() {
        mock.enqueue(429, "");
        mock.enqueueFixture("admin-graphql/products/product.json");
        long start = System.nanoTime();

        admin.execute(AdminQueries.product(PRODUCT_ID)).block();

        assertThat(millisSince(start)).isGreaterThanOrEqualTo(950);
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void aThrottledMutationIsSentAgain() {
        // THROTTLED in an HTTP 200 means the mutation was not processed
        mock.enqueueFixture("admin-graphql/errors/throttled.json");
        mock.enqueueJson(CREATED);

        assertThat(admin.execute(productCreate()).block().product().id()).isEqualTo(PRODUCT_ID);

        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void aThrottledResponseWithoutCostDataWaitsOneSecond() {
        mock.enqueueFixture("admin-graphql/errors/throttled-without-cost.json");
        mock.enqueueFixture("admin-graphql/products/product.json");
        long start = System.nanoTime();

        admin.execute(AdminQueries.product(PRODUCT_ID)).block();

        assertThat(millisSince(start)).isGreaterThanOrEqualTo(950);
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void aRequestThatStaysThrottledGivesUpAfterThreeRetries() {
        for (int i = 0; i < 4; i++) {
            mock.enqueueFixture("admin-graphql/errors/throttled.json");
        }

        RateLimitedException failure = catchThrowableOfType(RateLimitedException.class,
            () -> admin.execute(AdminQueries.product(PRODUCT_ID)).block());

        assertThat(failure.kind()).isEqualTo(ErrorKind.RATE_LIMITED);
        assertThat(failure.platformCode()).isEqualTo("THROTTLED");
        assertThat(mock.server.getRequestCount()).isEqualTo(4);
    }

    @Test
    void aGraphQlErrorThatIsNoThrottleIsNotSentAgain() {
        mock.enqueueFixture("admin-graphql/errors/validation-error.json");
        mock.enqueueFixture("admin-graphql/errors/max-cost-exceeded.json");
        mock.enqueueJson("{\"errors\": [{\"message\": \"Internal error\", \"extensions\": {\"code\": \"INTERNAL_SERVER_ERROR\"}}]}");

        CommerceException undefinedField = catchThrowableOfType(CommerceException.class,
            () -> admin.execute(AdminQueries.product(PRODUCT_ID)).block());
        CommerceException maxCost = catchThrowableOfType(CommerceException.class,
            () -> admin.execute(AdminQueries.product(PRODUCT_ID)).block());
        CommerceException internal = catchThrowableOfType(CommerceException.class,
            () -> admin.execute(AdminQueries.product(PRODUCT_ID)).block());

        assertThat(undefinedField).hasMessageContaining("Field 'invalidField' doesn't exist on type 'Product'");
        assertThat(maxCost.platformCode()).isEqualTo("MAX_COST_EXCEEDED");
        assertThat(internal.platformCode()).isEqualTo("INTERNAL_SERVER_ERROR");
        // one request each
        assertThat(mock.server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void aQueryIsSentAgainAfterA502() {
        mock.enqueue(502, "");
        mock.enqueueFixture("admin-graphql/products/product.json");
        long start = System.nanoTime();

        assertThat(admin.execute(AdminQueries.product(PRODUCT_ID)).block().title()).isEqualTo("Draft");

        assertThat(millisSince(start)).isGreaterThanOrEqualTo(950);
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void aMutationWhoseIdempotencyKeyHasNoValueIsSentOnceAfterA502() {
        for (String key : new String[] {null, "", "  "}) {
            mock.enqueue(502, "");
            CommerceException failure = catchThrowableOfType(CommerceException.class, () -> admin.execute(
                AdminMutations.inventoryAdjustQuantities(InventoryAdjustQuantitiesInput.builder().build()).idempotent(key)).block());
            assertThat(failure.httpStatus()).as("key '%s'", key).isEqualTo(502);
        }

        assertThat(mock.server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void aUsageRecordWithAnIdempotencyKeyIsSentAgainAfterA502WithTheSameKey() {
        mock.enqueue(502, "");
        mock.enqueueFixture("admin-graphql/billing/app-usage-record-create.json");

        admin.execute(AdminMutations.appUsageRecordCreate("gid://shopify/AppSubscriptionLineItem/1?v=1&index=0",
                MoneyInput.builder().amount(new BigDecimal("1.00")).currencyCode(CurrencyCode.USD).build(), "Super Mega Plan 1000 emails")
            .idempotencyKey("usage-key-1")
            .select(payload -> payload.appUsageRecord(record -> record.id()))).block();

        assertThat(mock.server.getRequestCount()).isEqualTo(2);
        String sent = mock.takeRequest().getBody().readUtf8();
        assertThat(sent).contains("appUsageRecordCreate(subscriptionLineItemId: $subscriptionLineItemId, price: $price, "
            + "description: $description, idempotencyKey: $idempotencyKey)").contains("\"idempotencyKey\":\"usage-key-1\"");
        assertThat(mock.takeRequest().getBody().readUtf8()).isEqualTo(sent);
    }

    @Test
    void aDocumentOfTheCallersOwnIsJudgedByWhatItIs() {
        // a mutation is sent once, whatever method sends it
        mock.enqueue(502, "");
        CommerceException failure = catchThrowableOfType(CommerceException.class, () -> admin.raw(
            "mutation { productCreate(product: {title: \"Board\"}) { product { id } } }", Map.of()).block());
        assertThat(failure.httpStatus()).isEqualTo(502);
        assertThat(mock.server.getRequestCount()).isEqualTo(1);

        mock.enqueue(502, "");
        mock.enqueueJson("{\"data\": {\"shop\": {\"name\": \"Snow Devil\"}}}");
        assertThat(admin.raw("query { shop { name } }", Map.of()).block().path("shop").path("name").asText()).isEqualTo("Snow Devil");
        assertThat(mock.server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void aRawMutationWithoutARealKeyOnEachOfItsRootFieldsIsSentOnceAfterA502() {
        String adjust = "inventoryAdjustQuantities(input: {reason: \"correction\", name: \"available\", changes: []})";
        String[] documents = {
            // a selection alias that reads like a key, on an ordinary create
            "mutation { productCreate(product: {title: \"Board\"}) { product { idempotencyKey: id } } }",
            // null and the empty string are no key
            "mutation { " + adjust + " @idempotent(key: null) { userErrors { message } } }",
            "mutation { " + adjust + " @idempotent(key: \"\") { userErrors { message } } }",
            // one keyed root field beside a create without a key
            "mutation { a: " + adjust + " @idempotent(key: \"key-1\") { userErrors { message } } "
                + "b: productCreate(product: {title: \"Board\"}) { product { id } } }"};
        for (String document : documents) {
            mock.enqueue(502, "");

            CommerceException failure = catchThrowableOfType(CommerceException.class, () -> admin.raw(document, Map.of()).block());

            assertThat(failure).as(document).isNotNull();
            assertThat(failure.httpStatus()).isEqualTo(502);
        }
        // Each was sent once: a second productCreate would have made a second product
        assertThat(mock.server.getRequestCount()).isEqualTo(documents.length);

        // The control: a raw mutation whose one root field carries a real key is sent again
        mock.enqueue(502, "");
        mock.enqueueJson("{\"data\": {\"inventoryAdjustQuantities\": {\"userErrors\": []}}}");
        admin.raw("mutation { " + adjust + " @idempotent(key: \"key-1\") { userErrors { message } } }", Map.of()).block();
        assertThat(mock.server.getRequestCount()).isEqualTo(documents.length + 2);
    }

    @Test
    void aRawMutationBehindACommentThatEndsWithACarriageReturnIsSentOnceAfterA502() throws InterruptedException {
        // Re-review of 2026-12-10: the comment hid the mutation, and the create was sent twice
        for (String eol : new String[] {"\r", "\r\n", "\n"}) {
            mock.enqueue(502, "");
            mock.enqueueJson(CREATED);

            CommerceException failure = catchThrowableOfType(CommerceException.class, () -> admin.raw(
                "# a comment" + eol + "mutation { productCreate(product: {title: \"Board\"}) { product { id } } }", Map.of()).block());

            assertThat(failure.httpStatus()).isEqualTo(502);
            assertThat(mock.takeRequest()).isNotNull();
            assertThat(mock.server.takeRequest(1500, java.util.concurrent.TimeUnit.MILLISECONDS)).as("a second productCreate").isNull();
            // Use up the answer that was not asked for
            admin.raw("{ shop { name } }", Map.of()).block();
            assertThat(mock.takeRequest()).isNotNull();
        }
        assertThat(mock.server.getRequestCount()).isEqualTo(6);
    }

    @Test
    void aRawMutationIsSentAgainOnlyForARootFieldTheSchemaNamesForItsKey() {
        // The directive on a mutation whose description does not document it, and the argument on one that has none
        String[] documents = {
            "mutation { productCreate(product: {title: \"Board\"}) @idempotent(key: \"key-1\") { product { id } } }",
            "mutation { productCreate(product: {title: \"Board\"}, idempotencyKey: \"key-1\") { product { id } } }",
            "mutation { inventoryAdjustQuantities(input: {reason: \"correction\", name: \"available\", changes: []}, idempotencyKey: \"key-1\") "
                + "{ userErrors { message } } }"};
        for (String document : documents) {
            mock.enqueue(502, "");
            CommerceException failure = catchThrowableOfType(CommerceException.class, () -> admin.raw(document, Map.of()).block());
            assertThat(failure).as(document).isNotNull();
            assertThat(failure.httpStatus()).isEqualTo(502);
        }
        assertThat(mock.server.getRequestCount()).isEqualTo(documents.length);

        // The control for the argument form: appUsageRecordCreate has the argument
        mock.enqueue(502, "");
        mock.enqueueFixture("admin-graphql/billing/app-usage-record-create.json");
        admin.raw("mutation($k: String) { appUsageRecordCreate(subscriptionLineItemId: \"gid://shopify/AppSubscriptionLineItem/1\", "
            + "price: {amount: \"1.00\", currencyCode: USD}, description: \"d\", idempotencyKey: $k) { appUsageRecord { id } } }",
            Map.of("k", "usage-key-1")).block();
        assertThat(mock.server.getRequestCount()).isEqualTo(documents.length + 2);
    }

    @Test
    void theMutationsThatTakeAKeyAreThoseTheStoredSchemaDocuments() {
        // Derived by the generator from shopify/spec/admin-2026-10.json: the description names "@idempotent"
        assertThat(AdminMutations.IDEMPOTENCY_DIRECTIVE).isEqualTo("idempotent");
        assertThat(AdminMutations.IDEMPOTENCY_DIRECTIVE_FIELDS).containsExactlyInAnyOrder(
            "inventoryActivate", "inventoryAdjustQuantities", "inventoryMoveQuantities", "inventorySetOnHandQuantities",
            "inventorySetQuantities", "inventoryShipmentAddItems", "inventoryShipmentCreate", "inventoryShipmentCreateInTransit",
            "inventoryShipmentReceive", "inventoryTransferCreate", "inventoryTransferCreateAsReadyToShip", "inventoryTransferDuplicate",
            "inventoryTransferSetItems", "locationActivate", "locationDeactivate", "refundCreate");
        assertThat(AdminMutations.IDEMPOTENCY_KEY_ARGUMENT_FIELDS).containsExactlyInAnyOrder("appUsageRecordCreate", "orderCreateMandatePayment");
        // The Storefront schema has no such directive, and one mutation with the argument
        assertThat(StorefrontMutations.IDEMPOTENCY_DIRECTIVE).isNull();
        assertThat(StorefrontMutations.IDEMPOTENCY_DIRECTIVE_FIELDS).isEmpty();
        assertThat(StorefrontMutations.IDEMPOTENCY_KEY_ARGUMENT_FIELDS).containsExactly("shopPayPaymentRequestSessionSubmit");
    }

    @Test
    void aStorefrontMutationIsSentOnceAfterA502() {
        mock.enqueue(502, "");

        CommerceException failure = catchThrowableOfType(CommerceException.class,
            () -> mock.shopify.storefront(MockShopify.STORE, ShopifyStorefrontAccess.publicToken("public-1"))
                .execute(StorefrontMutations.cartCreate().input(CartInput.builder().build())).block());

        assertThat(failure.kind()).isEqualTo(ErrorKind.SERVER);
        assertThat(mock.server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void aRest429WithoutRetryAfterIsSentAgainOneSecondLaterAndReportedWhenItDoesNotStop() {
        mock.enqueue(429, "{\"errors\": \"Exceeded 2 calls per second for api client. Reduce request rates to resume uninterrupted service.\"}");
        mock.enqueueJson("{\"shop\": {\"id\": 1}}");
        long start = System.nanoTime();

        mock.shopify.rest(MockShopify.STORE).get("/shop.json", com.fasterxml.jackson.databind.JsonNode.class).block();

        assertThat(millisSince(start)).isGreaterThanOrEqualTo(950);
        assertThat(mock.server.getRequestCount()).isEqualTo(2);

        for (int i = 0; i < 4; i++) {
            mock.server.enqueue(new MockResponse().setResponseCode(429).setHeader("Retry-After", "0.1"));
        }
        RateLimitedException failure = catchThrowableOfType(RateLimitedException.class,
            () -> mock.shopify.rest(MockShopify.STORE).get("/shop.json", com.fasterxml.jackson.databind.JsonNode.class).block());
        assertThat(failure.httpStatus()).isEqualTo(429);
        assertThat(mock.server.getRequestCount()).isEqualTo(6);
    }
}
