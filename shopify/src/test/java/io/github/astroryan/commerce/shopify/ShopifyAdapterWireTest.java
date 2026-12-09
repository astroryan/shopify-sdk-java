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
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.InventoryLevel;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shopify.ext.ShopifyInventory;
import io.github.astroryan.commerce.shopify.ext.ShopifyOrder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.util.List;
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

    private static final String SHOP_CURRENCY = "{\"data\": {\"shop\": {\"currencyCode\": \"USD\"}}}";

    @Test
    void aProductWithItsVariantsIsCreatedByOneProductSetAtTheVersionOfTheClient() {
        // the first write of a price in a store reads the shop's currency
        mock.enqueueJson(SHOP_CURRENCY);
        enqueueContract("product-create-get-delete", "01");

        client.products().create(samples.sample(CreateProduct.class)).block();

        assertThat(mock.server.getRequestCount()).isEqualTo(2);
        assertThat(mock.takeJson().path("query").asText()).isEqualTo("query shop { shop { currencyCode } }");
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
        mock.enqueueJson(SHOP_CURRENCY);
        mock.enqueueJson("{\"data\": {\"productSet\": {\"product\": null, \"userErrors\": "
            + "[{\"code\": \"BLANK\", \"field\": [\"input\", \"title\"], \"message\": \"Title can't be blank\"}]}}}");

        ValidationException failure = catchThrowableOfType(ValidationException.class,
            () -> client.products().create(samples.sample(CreateProduct.class)).block());

        assertUserError(failure, "productSet", new FieldError("input.title", "Title can't be blank", "BLANK"));
        // the read of the shop's currency, and the one write
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
    }

    /** Shopify takes an amount without a currency: 39,000 KRW would become 39,000 USD. */
    @Test
    void aPriceInAnotherCurrencyThanTheShopsIsRefusedAndTheCurrencyIsReadOncePerStore() {
        mock.enqueueJson(SHOP_CURRENCY);
        CreateVariant won = CreateVariant.builder().sku("sdk-contract-sku-won").price(Money.of("39000", "KRW")).build();
        UpdateVariant compareAt = UpdateVariant.builder().compareAtPrice(Money.of("45000", "KRW")).build();

        ValidationException onCreate = catchThrowableOfType(ValidationException.class,
            () -> client.products().create(CreateProduct.builder().title("Board").variant(won).build()).block());
        ValidationException onVariant = catchThrowableOfType(ValidationException.class,
            () -> client.variants().create("gid://shopify/Product/1101", won).block());
        // another adapter of the same entry object: the currency of a store is kept by the entry object
        CommerceClient again = mock.shopify.adapter().client(MockShopify.STORE);
        ValidationException onUpdate = catchThrowableOfType(ValidationException.class,
            () -> again.variants().update("gid://shopify/Product/1101", VARIANT_ID, compareAt).block());

        assertThat(onCreate.fieldErrors()).containsExactly(
            new FieldError("variants[0].price", "the shop's currency is USD, not KRW", null));
        assertThat(onVariant.fieldErrors()).extracting(FieldError::field).containsExactly("price");
        assertThat(onUpdate.fieldErrors()).extracting(FieldError::field).containsExactly("compareAtPrice");
        assertThat(mock.server.getRequestCount()).as("one read of the currency, no write").isEqualTo(1);
    }

    @Test
    void aWriteWithoutAPriceReadsNoCurrency() {
        enqueueContract("product-create-get-delete", "01");

        client.products().create(CreateProduct.builder().title("sdk-contract-product").build()).block();

        assertThat(mock.server.getRequestCount()).isEqualTo(1);
        assertThat(mock.takeJson().path("query").asText()).startsWith("mutation productSet(");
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
        // Corrected by the review of 2026-12-09: this assertion held the variables without changeFromQuantity.
        // The stored schema requires the key, also for "no check": it is on the wire as an explicit null
        assertThat(first.path("variables").toString()).isEqualTo("{\"input\":{\"reason\":\"correction\",\"name\":\"available\","
            + "\"changes\":[{\"delta\":3,\"inventoryItemId\":\"gid://shopify/InventoryItem/3101\",\"locationId\":\"gid://shopify/Location/7001\","
            + "\"changeFromQuantity\":null}]},"
            + "\"idempotencyKey\":\"key-1\"}");
        mock.takeRequest();
        JsonNode second = mock.takeJson();
        assertThat(second.path("variables").path("idempotencyKey").asText()).isEqualTo("key-of-the-caller");
        assertThat(second.path("variables").path("input").path("changes").get(0).path("delta").asInt()).isEqualTo(-1);
        assertThat(second.path("variables").path("input").path("changes").get(0).has("changeFromQuantity")).isTrue();
    }

    @Test
    void inventoryWritesAlwaysCarryChangeFromQuantityAsNullOrAsTheQuantityTheCallerExpects() {
        String location = "gid://shopify/Location/7001";
        String setAnswer = "{\"data\": {\"inventorySetQuantities\": {\"inventoryAdjustmentGroup\": {\"id\": \"gid://shopify/InventoryAdjustmentGroup/9001\", "
            + "\"changes\": [{\"name\": \"available\", \"delta\": 7, \"quantityAfterChange\": 7}]}, \"userErrors\": []}}}";
        String adjustAnswer = "{\"data\": {\"inventoryAdjustQuantities\": {\"inventoryAdjustmentGroup\": {\"id\": \"gid://shopify/InventoryAdjustmentGroup/9002\", "
            + "\"changes\": [{\"name\": \"available\", \"delta\": 2, \"quantityAfterChange\": 9}]}, \"userErrors\": []}}}";
        for (String answer : new String[] {setAnswer, setAnswer, adjustAnswer}) {
            mock.enqueueJson(VARIANT);
            mock.enqueueJson(answer);
        }

        // No expected quantity: Shopify is told so with an explicit null, not by leaving the key out
        client.inventory().set("gid://shopify/Product/1101", VARIANT_ID,
            SetInventory.builder().locationId(location).quantity(7).build()).block();
        // The caller expects 0 at the location: Shopify refuses the write when it finds another quantity
        client.inventory().set("gid://shopify/Product/1101", VARIANT_ID,
            SetInventory.builder().locationId(location).quantity(7).extension(ShopifyInventory.changeFromQuantity(0)).build()).block();
        client.inventory().adjust("gid://shopify/Product/1101", VARIANT_ID,
            AdjustInventory.builder().locationId(location).delta(2).extension(ShopifyInventory.changeFromQuantity(7)).build()).block();

        mock.takeRequest();
        JsonNode set = mock.takeJson().path("variables").path("input").path("quantities").get(0);
        assertThat(set.toString()).isEqualTo("{\"inventoryItemId\":\"gid://shopify/InventoryItem/3101\",\"locationId\":\"" + location
            + "\",\"quantity\":7,\"changeFromQuantity\":null}");
        mock.takeRequest();
        JsonNode setExpecting = mock.takeJson().path("variables").path("input").path("quantities").get(0);
        assertThat(setExpecting.path("changeFromQuantity").isInt()).isTrue();
        assertThat(setExpecting.path("changeFromQuantity").asInt()).isZero();
        mock.takeRequest();
        JsonNode adjustExpecting = mock.takeJson().path("variables").path("input").path("changes").get(0);
        assertThat(adjustExpecting.path("changeFromQuantity").asInt()).isEqualTo(7);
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
            .startsWith("mutation orderCancel($orderId: ID!, $restock: Boolean!, $reason: OrderCancelReason!, "
                + "$refundMethod: OrderCancelRefundMethodInput, $notifyCustomer: Boolean")
            .contains("orderCancel(orderId: $orderId, restock: $restock, reason: $reason, refundMethod: $refundMethod, "
                + "notifyCustomer: $notifyCustomer)")
            .contains("jobResult { done order {")
            .contains("orderCancelUserErrors { code field message }");
        assertThat(sent.path("variables").path("orderId").asText()).isEqualTo("gid://shopify/Order/5002");
        assertThat(sent.path("variables").path("reason").asText()).isEqualTo("CUSTOMER");
        assertThat(sent.path("variables").path("restock").asBoolean()).isTrue();
        // the sample asks for neither a refund nor a message: both are sent as "no"
        assertThat(sent.path("variables").path("notifyCustomer").asBoolean(true)).isFalse();
        assertThat(sent.path("variables").path("refundMethod").toString()).isEqualTo("{\"originalPaymentMethodsRefund\":false}");
    }

    @Test
    void aCancellationRefundsAndNotifiesOnlyWhenTheRequestAsksForIt() {
        enqueueContract("order-cancel", "01");

        client.orders().cancel("gid://shopify/Order/5002", CancelOrder.builder().refund(true).notifyCustomer(true).build()).block();

        JsonNode variables = mock.takeJson().path("variables");
        assertThat(variables.path("refundMethod").toString()).isEqualTo("{\"originalPaymentMethodsRefund\":true}");
        assertThat(variables.path("notifyCustomer").asBoolean(false)).isTrue();
        // the deprecated argument is not used
        assertThat(variables.has("refund")).isFalse();
    }

    @Test
    void anOrderListAsksForTheNewestFirstAlsoOnALaterPageAndWithAFilter() {
        enqueueContract("order-list", "01");
        enqueueContract("order-list", "01");

        client.orders().list(OrderQuery.builder().build()).block();
        client.orders().list(OrderQuery.builder().cursor("cursor-1").status(OrderStatus.OPEN).build()).block();

        JsonNode first = mock.takeJson();
        assertThat(first.path("query").asText()).contains("sortKey: $sortKey").contains("reverse: $reverse");
        assertThat(first.path("variables").path("sortKey").asText()).isEqualTo("CREATED_AT");
        assertThat(first.path("variables").path("reverse").asBoolean(false)).isTrue();
        JsonNode later = mock.takeJson().path("variables");
        assertThat(later.path("sortKey").asText()).isEqualTo("CREATED_AT");
        assertThat(later.path("reverse").asBoolean(false)).isTrue();
        assertThat(later.path("after").asText()).isEqualTo("cursor-1");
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
        enqueueContract("fulfillment-create-update-tracking", "05");

        client.fulfillments().create("gid://shopify/Order/5003", samples.sample(CreateFulfillment.class)).block();
        client.fulfillments().updateTracking("gid://shopify/Order/5003", "gid://shopify/Fulfillment/6202",
            samples.sample(UpdateTracking.class)).block();

        assertThat(mock.takeJson().path("query").asText()).startsWith("query order($id: ID!").contains("fulfillmentOrders(");
        JsonNode create = mock.takeJson();
        assertThat(create.path("query").asText()).contains("fulfillmentCreate(fulfillment: $fulfillment)")
            .doesNotContain("fulfillmentCreateV2").contains("userErrors { field message }");
        assertThat(create.path("variables").path("fulfillment").toString()).isEqualTo(
            // the sample asks for no message to the customer: the "no" is sent
            "{\"trackingInfo\":{\"number\":\"sdk-contract-track-1\",\"url\":\"https://sdk-contract.example/track/1\",\"company\":\"Other\"},"
                + "\"notifyCustomer\":false,"
                + "\"lineItemsByFulfillmentOrder\":[{\"fulfillmentOrderId\":\"gid://shopify/FulfillmentOrder/6001\"}]}");
        // Corrected by the review of 2026-12-09: this test held three requests, the tracking update without a read
        // before it. The fulfillment is now read first, also for a complete update, so that its order is checked
        JsonNode read = mock.takeJson();
        assertThat(read.path("query").asText()).startsWith("query fulfillment($id: ID!").contains("order { id }");
        assertThat(read.path("variables").path("id").asText()).isEqualTo("gid://shopify/Fulfillment/6202");
        JsonNode update = mock.takeJson();
        assertThat(update.path("query").asText())
            .contains("fulfillmentTrackingInfoUpdate(fulfillmentId: $fulfillmentId, trackingInfoInput: $trackingInfoInput, "
                + "notifyCustomer: $notifyCustomer)")
            .doesNotContain("fulfillmentTrackingInfoUpdateV2");
        assertThat(update.path("variables").path("notifyCustomer").asBoolean(true)).isFalse();
        assertThat(mock.server.getRequestCount()).isEqualTo(4);
    }

    @Test
    void aTrackingUpdateForAFulfillmentOfAnotherOrderWritesNothingWhetherItIsCompleteOrPartial() {
        // Fulfillment 6202 belongs to order 5003; the caller names order 5002
        UpdateTracking complete = UpdateTracking.builder().trackingNumber("other-1").trackingCompany("Other")
            .trackingUrl("https://sdk-contract.example/track/other").notifyCustomer(true).build();
        UpdateTracking partial = UpdateTracking.builder().trackingNumber("other-2").build();

        for (UpdateTracking request : new UpdateTracking[] {complete, partial}) {
            enqueueContract("fulfillment-create-update-tracking", "04");

            CommerceException failure = catchThrowableOfType(CommerceException.class, () -> client.fulfillments()
                .updateTracking("gid://shopify/Order/5002", "gid://shopify/Fulfillment/6202", request).block());

            assertThat(failure).as("the tracking of another order's fulfillment was changed").isNotNull();
            assertThat(failure.kind()).isEqualTo(ErrorKind.NOT_FOUND);
            assertThat(failure).hasMessageContaining("gid://shopify/Fulfillment/6202").hasMessageContaining("gid://shopify/Order/5002");
        }

        // Two reads, and no mutation: nothing was written and no customer was told
        assertThat(mock.server.getRequestCount()).isEqualTo(2);
        assertThat(mock.takeJson().path("query").asText()).startsWith("query fulfillment(");
        assertThat(mock.takeJson().path("query").asText()).startsWith("query fulfillment(");
    }

    @Test
    void aFulfillmentOfSeveralLinesIsNotCreatedWhenOneOfThemCannotBeFulfilledAsRequested() {
        String order = "gid://shopify/Order/5003";
        // The order has one open line, 5301, of which 2 are left
        List<List<FulfillmentLine>> requests = List.of(
            // all that is left of two lines, one of which is not on the order (or is already shipped)
            List.of(new FulfillmentLine("gid://shopify/LineItem/5301", null), new FulfillmentLine("gid://shopify/LineItem/5399", null)),
            List.of(new FulfillmentLine("gid://shopify/LineItem/5399", null), new FulfillmentLine("gid://shopify/LineItem/5301", null)),
            // a quantity of a line that is not there, beside a line that is
            List.of(new FulfillmentLine("gid://shopify/LineItem/5301", 1), new FulfillmentLine("gid://shopify/LineItem/5399", 1)),
            // more than is left
            List.of(new FulfillmentLine("gid://shopify/LineItem/5301", 3)));

        for (List<FulfillmentLine> lines : requests) {
            enqueueContract("fulfillment-create-update-tracking", "01");

            ValidationException failure = catchThrowableOfType(ValidationException.class, () -> client.fulfillments()
                .create(order, CreateFulfillment.builder().lines(lines).notifyCustomer(true).build()).block());

            assertThat(failure).as("a subset of %s was fulfilled", lines).isNotNull();
            assertThat(failure.fieldErrors()).extracting(FieldError::field).containsExactly("lines");
        }

        // One read of the fulfillment orders per attempt, and no fulfillmentCreate
        assertThat(mock.server.getRequestCount()).isEqualTo(requests.size());
        for (int i = 0; i < requests.size(); i++) {
            assertThat(mock.takeJson().path("query").asText()).startsWith("query order(");
        }
    }

    @Test
    void aFulfillmentOfTheLinesThatCanAllBeFulfilledIsCreated() {
        enqueueContract("fulfillment-create-update-tracking", "01");
        enqueueContract("fulfillment-create-update-tracking", "02");

        client.fulfillments().create("gid://shopify/Order/5003", CreateFulfillment.builder()
            .lines(List.of(new FulfillmentLine("gid://shopify/LineItem/5301", null))).build()).block();

        mock.takeRequest();
        assertThat(mock.takeJson().path("variables").path("fulfillment").path("lineItemsByFulfillmentOrder").toString()).isEqualTo(
            "[{\"fulfillmentOrderId\":\"gid://shopify/FulfillmentOrder/6001\","
                + "\"fulfillmentOrderLineItems\":[{\"id\":\"gid://shopify/FulfillmentOrderLineItem/6101\",\"quantity\":2}]}]");
    }

    // Re-review of 2026-12-10: the largest int stood for "all that is left", so a request for 2,147,483,647 units
    // shipped the 2 that were left, and quantities of one line added up in an int
    @Test
    void aQuantityIsNeverTakenForAllThatIsLeftHoweverLargeItIs() {
        String order = "gid://shopify/Order/5003";
        String line = "gid://shopify/LineItem/5301";
        // The order has one open line, 5301, of which 2 are left
        List<List<FulfillmentLine>> refused = List.of(
            List.of(new FulfillmentLine(line, Integer.MAX_VALUE)),
            // the same line named several times: the quantities add up, beyond an int too
            List.of(new FulfillmentLine(line, Integer.MAX_VALUE), new FulfillmentLine(line, Integer.MAX_VALUE)),
            List.of(new FulfillmentLine(line, Integer.MAX_VALUE), new FulfillmentLine(line, Integer.MAX_VALUE),
                new FulfillmentLine(line, 4)),
            List.of(new FulfillmentLine(line, 1), new FulfillmentLine(line, 1), new FulfillmentLine(line, 1)),
            List.of(new FulfillmentLine(line, 2), new FulfillmentLine(line, 1)));
        for (List<FulfillmentLine> lines : refused) {
            enqueueContract("fulfillment-create-update-tracking", "01");

            ValidationException failure = catchThrowableOfType(ValidationException.class, () -> client.fulfillments()
                .create(order, CreateFulfillment.builder().lines(lines).build()).block());

            assertThat(failure).as("%s was fulfilled", lines).isNotNull();
            assertThat(failure).hasMessageContaining("not that much");
        }
        assertThat(mock.server.getRequestCount()).as("no fulfillmentCreate was sent").isEqualTo(refused.size());
        for (int i = 0; i < refused.size(); i++) {
            assertThat(mock.takeJson().path("query").asText()).startsWith("query order(");
        }

        // Repeated lines that add up to what is left are fulfilled as their sum, and a line without a quantity
        // beside one with a quantity is "all that is left"
        for (List<FulfillmentLine> lines : List.of(
            List.of(new FulfillmentLine(line, 1), new FulfillmentLine(line, 1)),
            List.of(new FulfillmentLine(line, 1), new FulfillmentLine(line, null)),
            List.of(new FulfillmentLine(line, Integer.MAX_VALUE), new FulfillmentLine(line, null)))) {
            enqueueContract("fulfillment-create-update-tracking", "01");
            enqueueContract("fulfillment-create-update-tracking", "02");

            client.fulfillments().create(order, CreateFulfillment.builder().lines(lines).build()).block();

            mock.takeRequest();
            assertThat(mock.takeJson().path("variables").path("fulfillment").path("lineItemsByFulfillmentOrder").toString())
                .as("%s", lines).isEqualTo("[{\"fulfillmentOrderId\":\"gid://shopify/FulfillmentOrder/6001\","
                    + "\"fulfillmentOrderLineItems\":[{\"id\":\"gid://shopify/FulfillmentOrderLineItem/6101\",\"quantity\":2}]}]");
        }
        // One unit of the two is a quantity like any other
        enqueueContract("fulfillment-create-update-tracking", "01");
        enqueueContract("fulfillment-create-update-tracking", "02");
        client.fulfillments().create(order, CreateFulfillment.builder().lines(List.of(new FulfillmentLine(line, 1))).build()).block();
        mock.takeRequest();
        assertThat(mock.takeJson().path("variables").path("fulfillment").path("lineItemsByFulfillmentOrder").path(0)
            .path("fulfillmentOrderLineItems").path(0).path("quantity").asInt()).isEqualTo(1);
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
