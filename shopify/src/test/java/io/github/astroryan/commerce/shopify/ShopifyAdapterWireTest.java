package io.github.astroryan.commerce.shopify;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.model.AdjustInventory;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shopify.ext.ShopifyInventory;
import io.github.astroryan.commerce.shopify.ext.ShopifyOrder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

/**
 * What the adapter puts on the wire for the writes whose shape Shopify changed between API versions,
 * and that a refusal in a mutation's payload reaches the caller. The contract fixtures hold the
 * variables of every unified operation; these tests add the documents.
 */
class ShopifyAdapterWireTest {

    private static final String VARIANT_ID = "gid://shopify/ProductVariant/2101";
    private static final String VARIANT = "{\"data\": {\"productVariant\": {\"id\": \"" + VARIANT_ID + "\", "
        + "\"product\": {\"id\": \"gid://shopify/Product/1101\"}, \"inventoryItem\": {\"id\": \"gid://shopify/InventoryItem/3101\", \"tracked\": true}}}}";

    private final MockShopify mock = new MockShopify().withToken("access-1");
    private final AtomicInteger keys = new AtomicInteger();
    private final CommerceClient client = mock.shopify.adapter(() -> "key-" + keys.incrementAndGet()).client(MockShopify.STORE);
    private final ShopifyMockBackend samples = new ShopifyMockBackend();

    @AfterEach
    void close() {
        mock.close();
    }

    /** The response of a step of a contract scenario: these files have the shape of the adapter's selections. */
    private void enqueueContract(String scenario, String step) {
        mock.enqueueJson(contract(scenario, step).toString());
    }

    private JsonNode contract(String scenario, String step) {
        try (InputStream in = getClass().getResourceAsStream("/contract/" + scenario + "/" + step + "-response.json")) {
            return mock.runtime.mapper().readTree(in).path("body");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void assertUserError(ValidationException failure, String operation, FieldError error) {
        assertThat(failure.kind()).isEqualTo(ErrorKind.VALIDATION);
        assertThat(failure.store()).isEqualTo(MockShopify.STORE);
        assertThat(failure.fieldErrors()).containsExactly(error);
        assertThat(failure).hasMessageContaining(operation).hasMessageContaining(error.message());
    }

    @Test
    void aProductWithItsVariantsIsCreatedByOneProductSetAtTheVersionOfTheClient() {
        enqueueContract("product-create-get-delete", "01");

        client.products().create(samples.sample(CreateProduct.class)).block();

        assertThat(mock.server.getRequestCount()).isEqualTo(1);
        var request = mock.takeRequest();
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/graphql.json");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo("access-1");
        JsonNode body;
        try {
            body = mock.runtime.mapper().readTree(request.getBody().readUtf8());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertThat(body.path("query").asText()).startsWith("mutation productSet($input: ProductSetInput!")
            .contains("productSet(input: $input")
            .contains("userErrors { code field message }");
        JsonNode input = body.path("variables").path("input");
        assertThat(input.path("title").asText()).isEqualTo("sdk-contract-product");
        assertThat(input.path("status").asText()).isEqualTo("DRAFT");
        assertThat(input.path("variants").get(0).path("sku").asText()).isEqualTo("sdk-contract-sku");
        assertThat(input.path("variants").get(0).path("price").asText()).isEqualTo("19.90");
        // what CustomerInput and ProductInput lost in 2024-04 and later is not sent
        assertThat(input.has("images")).isFalse();
        assertThat(input.has("bodyHtml")).isFalse();
    }

    @Test
    void userErrorsOfAProductWriteReachTheCaller() {
        mock.enqueueJson("{\"data\": {\"productSet\": {\"product\": null, \"userErrors\": "
            + "[{\"code\": \"BLANK\", \"field\": [\"input\", \"title\"], \"message\": \"Title can't be blank\"}]}}}");

        ValidationException failure = catchThrowableOfType(ValidationException.class,
            () -> client.products().create(samples.sample(CreateProduct.class)).block());

        assertUserError(failure, "productSet", new FieldError("input.title", "Title can't be blank", "BLANK"));
        assertThat(mock.server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void anInventoryAdjustmentIsInventoryAdjustQuantitiesWithANewIdempotencyKeyEachTime() {
        for (int delta : new int[] {3, -1}) {
            mock.enqueueJson(VARIANT);
            mock.enqueueJson("{\"data\": {\"inventoryAdjustQuantities\": {\"inventoryAdjustmentGroup\": {\"id\": \"gid://shopify/InventoryAdjustmentGroup/9002\", "
                + "\"changes\": [{\"name\": \"available\", \"delta\": " + delta + ", \"quantityAfterChange\": 8}]}, \"userErrors\": []}}}");
        }

        InventoryLevel level = client.inventory().adjust("gid://shopify/Product/1101", VARIANT_ID,
            AdjustInventory.builder().locationId("gid://shopify/Location/7001").delta(3).build()).block();
        client.inventory().adjust("gid://shopify/Product/1101", VARIANT_ID,
            AdjustInventory.builder().locationId("gid://shopify/Location/7001").delta(-1)
                .extension(ShopifyInventory.idempotencyKey("key-of-the-caller")).build()).block();

        assertThat(level.available()).isEqualTo(8);
        assertThat(mock.takeJson().path("query").asText()).startsWith("query productVariant($id: ID!)");
        JsonNode first = mock.takeJson();
        assertThat(first.path("query").asText())
            .startsWith("mutation inventoryAdjustQuantities($input: InventoryAdjustQuantitiesInput!, $idempotencyKey: String!)")
            .contains("inventoryAdjustQuantities(input: $input) @idempotent(key: $idempotencyKey)")
            .contains("userErrors { code field message }");
        assertThat(first.path("variables").toString()).isEqualTo("{\"input\":{\"reason\":\"correction\",\"name\":\"available\","
            + "\"changes\":[{\"delta\":3,\"inventoryItemId\":\"gid://shopify/InventoryItem/3101\",\"locationId\":\"gid://shopify/Location/7001\"}]},"
            + "\"idempotencyKey\":\"key-1\"}");
        mock.takeRequest();
        JsonNode second = mock.takeJson();
        assertThat(second.path("variables").path("idempotencyKey").asText()).isEqualTo("key-of-the-caller");
        assertThat(second.path("variables").path("input").path("changes").get(0).path("delta").asInt()).isEqualTo(-1);
    }

    @Test
    void anInventoryAdjustmentWithoutAKeyOfTheCallerGetsADifferentKeyEachTime() {
        for (int i = 0; i < 2; i++) {
            mock.enqueueJson(VARIANT);
            mock.enqueueJson("{\"data\": {\"inventoryAdjustQuantities\": {\"inventoryAdjustmentGroup\": {\"id\": \"gid://shopify/InventoryAdjustmentGroup/9002\", "
                + "\"changes\": [{\"name\": \"available\", \"delta\": 1, \"quantityAfterChange\": 8}]}, \"userErrors\": []}}}");
        }
        // the adapter as an application gets it: keys are random
        CommerceClient real = mock.shopify.adapter().client(MockShopify.STORE);
        AdjustInventory adjustment = AdjustInventory.builder().locationId("gid://shopify/Location/7001").delta(1).build();

        real.inventory().adjust("gid://shopify/Product/1101", VARIANT_ID, adjustment).block();
        real.inventory().adjust("gid://shopify/Product/1101", VARIANT_ID, adjustment).block();

        mock.takeRequest();
        String first = mock.takeJson().path("variables").path("idempotencyKey").asText();
        mock.takeRequest();
        String second = mock.takeJson().path("variables").path("idempotencyKey").asText();
        assertThat(first).isNotBlank().isNotEqualTo(second);
        assertThat(second).isNotBlank();
    }

    @Test
    void userErrorsOfAnInventoryAdjustmentReachTheCaller() {
        mock.enqueueJson(VARIANT);
        mock.enqueueFixture("admin-graphql/inventory/inventory-adjust-quantities-user-errors.json");

        ValidationException failure = catchThrowableOfType(ValidationException.class,
            () -> client.inventory().adjust("gid://shopify/Product/1101", VARIANT_ID,
                AdjustInventory.builder().locationId("gid://shopify/Location/7001").delta(3).build()).block());

        assertUserError(failure, "inventoryAdjustQuantities", new FieldError("input.changes.0.changeFromQuantity",
            "The specified compare quantity does not match the persisted quantity.", "CHANGE_FROM_QUANTITY_STALE"));
        // no second attempt by the adapter
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void anOrderIsCancelledWithReasonRestockAndNotificationAndReadFromTheJobResult() {
        enqueueContract("order-cancel", "01");

        Order order = client.orders().cancel("gid://shopify/Order/5002", samples.sample(CancelOrder.class)).block();

        assertThat(order.cancelledAt()).isNotNull();
        assertThat(mock.server.getRequestCount()).isEqualTo(1);
        JsonNode sent = mock.takeJson();
        assertThat(sent.path("query").asText())
            .startsWith("mutation orderCancel($orderId: ID!, $restock: Boolean!, $reason: OrderCancelReason!, $notifyCustomer: Boolean")
            .contains("orderCancel(orderId: $orderId, restock: $restock, reason: $reason, notifyCustomer: $notifyCustomer)")
            .contains("jobResult { done order {")
            .contains("orderCancelUserErrors { code field message }");
        assertThat(sent.path("variables").path("orderId").asText()).isEqualTo("gid://shopify/Order/5002");
        assertThat(sent.path("variables").path("reason").asText()).isEqualTo("CUSTOMER");
        assertThat(sent.path("variables").path("restock").asBoolean()).isTrue();
        assertThat(sent.path("variables").path("notifyCustomer").asBoolean(true)).isFalse();
    }

    /** {@code CancelOrder.reason} is free text for the merchant on every platform; Shopify's own reasons are six names. */
    @Test
    void aCancelReasonThatIsNoneOfShopifysNamesIsSentAsOtherWithTheTextAsTheStaffNote() {
        enqueueContract("order-cancel", "01");
        enqueueContract("order-cancel", "01");

        client.orders().cancel("gid://shopify/Order/5002", CancelOrder.builder().reason("The customer ordered twice").build()).block();
        client.orders().cancel("gid://shopify/Order/5002", CancelOrder.builder().reason(" fraud ").build()).block();

        JsonNode freeText = mock.takeJson();
        assertThat(freeText.path("query").asText()).contains("staffNote: $staffNote");
        assertThat(freeText.path("variables").path("reason").asText()).isEqualTo("OTHER");
        assertThat(freeText.path("variables").path("staffNote").asText()).isEqualTo("The customer ordered twice");
        JsonNode named = mock.takeJson();
        assertThat(named.path("variables").path("reason").asText()).isEqualTo("FRAUD");
        assertThat(named.path("variables").has("staffNote")).isFalse();
    }

    @Test
    void aCancelReasonLongerThanAStaffNoteIsRefusedBeforeAnyRequest() {
        ValidationException failure = catchThrowableOfType(ValidationException.class, () -> client.orders()
            .cancel("gid://shopify/Order/5002", CancelOrder.builder().reason("x".repeat(256)).build()).block());

        assertThat(failure.fieldErrors()).extracting(FieldError::field).containsExactly("reason");
        assertThat(mock.server.getRequestCount()).isZero();
    }

    /** The stored schema gives the {@code status} term of the product search the default {@code active}. */
    @Test
    void aProductListNamesEveryStatusSoThatDraftAndArchivedProductsAreListedToo() {
        enqueueContract("paging-pages-and-list-all", "01");
        enqueueContract("paging-pages-and-list-all", "02");

        String cursor = client.products().list(ProductQuery.builder().pageSize(2).build()).block().nextCursor();
        client.products().list(ProductQuery.builder().pageSize(2).cursor(cursor).build()).block();

        JsonNode first = mock.takeJson();
        assertThat(first.path("query").asText()).contains("products(first: $first, query: $query)");
        assertThat(first.path("variables").path("query").asText()).isEqualTo("status:active,archived,draft,unlisted");
        // a GraphQL cursor continues the search it came from only when the search is sent again
        assertThat(mock.takeJson().path("variables").path("query").asText()).isEqualTo("status:active,archived,draft,unlisted");
    }

    @Test
    void userErrorsOfOrderCancelReachTheCaller() {
        mock.enqueueFixture("admin-graphql/orders/order-cancel-user-errors.json");

        ValidationException failure = catchThrowableOfType(ValidationException.class,
            () -> client.orders().cancel("gid://shopify/Order/5002", samples.sample(CancelOrder.class)).block());

        assertUserError(failure, "orderCancel", new FieldError("orderId", "Cannot cancel a fulfilled order", "INVALID"));
        assertThat(mock.server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void aFulfillmentIsCreatedAndItsTrackingUpdatedWithTheMutationsThatAreNotV2() {
        enqueueContract("fulfillment-create-update-tracking", "01");
        enqueueContract("fulfillment-create-update-tracking", "02");
        enqueueContract("fulfillment-create-update-tracking", "04");

        client.fulfillments().create("gid://shopify/Order/5003", samples.sample(CreateFulfillment.class)).block();
        client.fulfillments().updateTracking("gid://shopify/Order/5003", "gid://shopify/Fulfillment/6202",
            samples.sample(UpdateTracking.class)).block();

        assertThat(mock.takeJson().path("query").asText()).startsWith("query order($id: ID!").contains("fulfillmentOrders(");
        JsonNode create = mock.takeJson();
        assertThat(create.path("query").asText()).contains("fulfillmentCreate(fulfillment: $fulfillment)")
            .doesNotContain("fulfillmentCreateV2").contains("userErrors { field message }");
        assertThat(create.path("variables").path("fulfillment").toString()).isEqualTo(
            "{\"trackingInfo\":{\"number\":\"sdk-contract-track-1\",\"url\":\"https://sdk-contract.example/track/1\",\"company\":\"Other\"},"
                + "\"lineItemsByFulfillmentOrder\":[{\"fulfillmentOrderId\":\"gid://shopify/FulfillmentOrder/6001\"}]}");
        JsonNode update = mock.takeJson();
        assertThat(update.path("query").asText())
            .contains("fulfillmentTrackingInfoUpdate(fulfillmentId: $fulfillmentId, trackingInfoInput: $trackingInfoInput)")
            .doesNotContain("fulfillmentTrackingInfoUpdateV2");
        assertThat(mock.server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void userErrorsOfFulfillmentCreateReachTheCaller() {
        enqueueContract("fulfillment-create-update-tracking", "01");
        mock.enqueueFixture("admin-graphql/fulfillment/fulfillment-create-user-errors.json");

        ValidationException failure = catchThrowableOfType(ValidationException.class,
            () -> client.fulfillments().create("gid://shopify/Order/5003", samples.sample(CreateFulfillment.class)).block());

        assertThat(failure.kind()).isEqualTo(ErrorKind.VALIDATION);
        assertThat(failure.fieldErrors()).hasSize(1);
        assertThat(failure).hasMessageContaining("fulfillmentCreate");
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void userErrorsOfCustomerCreateReachTheCaller() {
        mock.enqueueFixture("admin-graphql/customers/customer-create-user-errors.json");

        ValidationException failure = catchThrowableOfType(ValidationException.class,
            () -> client.customers().create(samples.sample(CreateCustomer.class)).block());

        assertThat(failure.fieldErrors()).hasSize(1);
        assertThat(failure).hasMessageContaining("customerCreate");
        JsonNode sent = mock.takeJson();
        assertThat(sent.path("query").asText()).startsWith("mutation customerCreate($input: CustomerInput!")
            .contains("customerCreate(input: $input)");
        assertThat(sent.path("variables").path("input").toString())
            .isEqualTo("{\"email\":\"sdk-contract@example.com\",\"firstName\":\"Sdk\",\"lastName\":\"Contract\"}");
    }

    @Test
    void aWebhookIsSubscribedWithItsAddressAsUriAndUserErrorsReachTheCaller() {
        enqueueContract("webhook-subscribe-list-unsubscribe", "01");
        mock.enqueueFixture("admin-graphql/webhooks/webhook-subscription-create-user-errors.json");
        URI address = URI.create("https://sdk-contract.example/webhooks/shopify");

        client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, address).block();
        ValidationException failure = catchThrowableOfType(ValidationException.class,
            () -> client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, address).block());

        JsonNode sent = mock.takeJson();
        assertThat(sent.path("query").asText())
            .contains("webhookSubscriptionCreate(topic: $topic, webhookSubscription: $webhookSubscription)")
            .doesNotContain("callbackUrl");
        assertThat(sent.path("variables").toString()).isEqualTo("{\"topic\":\"ORDERS_CREATE\","
            + "\"webhookSubscription\":{\"format\":\"JSON\",\"uri\":\"https://sdk-contract.example/webhooks/shopify\"}}");
        assertThat(failure.fieldErrors()).hasSize(1);
        assertThat(failure).hasMessageContaining("webhookSubscriptionCreate");
    }

    @Test
    void aStatusOfALaterApiVersionIsUnknownAndItsNameStaysInTheExtension() {
        String order = contract("order-get", "01").toString()
            .replace("\"PAID\"", "\"A_STATUS_ADDED_LATER\"").replace("\"UNFULFILLED\"", "\"ANOTHER_ONE_ADDED_LATER\"");
        mock.enqueueJson(order);

        Order read = client.orders().get("gid://shopify/Order/5001").block();

        assertThat(read.paymentStatus()).isEqualTo(PaymentStatus.UNKNOWN);
        assertThat(read.fulfillmentStatus()).isEqualTo(FulfillmentStatus.UNKNOWN);
        assertThat(read.total().amount()).isEqualByComparingTo("709.95");
        assertThat(read.extension(ShopifyOrder.class)).isPresent();
    }

    @Test
    void aStoreWithoutProductsGivesAnEmptyPageWithoutACursor() {
        mock.enqueueJson("{\"data\": {\"products\": {\"nodes\": [], \"pageInfo\": {\"hasNextPage\": false, \"endCursor\": null}}}}");

        var page = client.products().list(io.github.astroryan.commerce.model.ProductQuery.builder().build()).block();

        assertThat(page.items()).isEmpty();
        assertThat(page.nextCursor()).isNull();
    }

    @Test
    void aTopLevelGraphQlErrorReachesTheCallerAsItIs() {
        mock.enqueueFixture("admin-graphql/errors/validation-error.json");

        CommerceException failure = catchThrowableOfType(CommerceException.class,
            () -> client.products().get("gid://shopify/Product/1001").block());

        assertThat(failure).hasMessageContaining("Field 'invalidField' doesn't exist on type 'Product'");
        assertThat(mock.server.getRequestCount()).isEqualTo(1);
    }
}
