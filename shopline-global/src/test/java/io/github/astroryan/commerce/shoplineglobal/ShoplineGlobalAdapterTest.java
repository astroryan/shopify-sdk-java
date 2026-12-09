package io.github.astroryan.commerce.shoplineglobal;

import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.FieldError;
import io.github.astroryan.commerce.error.UnsupportedCapabilityException;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.model.Address;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateCustomer;
import io.github.astroryan.commerce.model.CreateFulfillment;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.model.FulfillmentLine;
import io.github.astroryan.commerce.model.FulfillmentStatus;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.OptionValue;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.OrderStatus;
import io.github.astroryan.commerce.model.PaymentStatus;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductOption;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.SetInventory;
import io.github.astroryan.commerce.model.UpdateCustomer;
import io.github.astroryan.commerce.model.UpdateTracking;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.ShoplineGlobalAdminApi;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.OrderManagementApi.GetRefundsAssociatedWithAnOrderRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.GetRefundsAssociatedWithAnOrderResponse;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalOrder;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalProduct;
import io.github.astroryan.commerce.shoplineglobal.ext.ShoplineGlobalVariant;
import io.github.astroryan.commerce.shoplineglobal.graphql.ShoplineGlobalAdminGraphQl;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.Test;
import org.reactivestreams.Publisher;
import reactor.core.publisher.Flux;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the contract kit does not ask of the SHOPLINE global adapter: the currency it keeps per store, the
 * requests it refuses before sending, and the fields of its mappers that no scenario reads.
 */
class ShoplineGlobalAdapterTest extends MockStoreTest {

    private static final String SHOP = "{\"data\":{\"currency\":\"USD\",\"name\":\"Acme\",\"domain\":\"acme.myshopline.com\","
        + "\"iana_timezone\":\"Asia/Shanghai\",\"language\":\"en\"}}";
    private static final String PRODUCT = "{\"product\":{\"id\":\"16074999775283433032262925\",\"title\":\"A product title\","
        + "\"body_html\":\"This is a description\",\"handle\":\"shopline-2026-4-28-1\",\"status\":\"active\",\"vendor\":\"SHOPLINE\","
        + "\"tags\":\"tag1,tag2\",\"subtitle\":\"This is a subtitle\",\"spu\":\"S000001\",\"product_category\":\"Electronic\","
        + "\"standard_category_id\":\"\",\"path\":\"/my-product-29\",\"created_at\":\"2026-04-27T20:33:25-11:00\","
        + "\"updated_at\":\"2026-04-27T20:38:52-11:00\","
        + "\"media\":[{\"alt\":\"This is a media alt\",\"content_type\":\"IMAGE\",\"id\":\"1\",\"src\":\"https://img.example/a.png\"},"
        + "{\"alt\":\"\",\"content_type\":\"VIDEO\",\"id\":\"2\",\"src\":\"https://img.example/a.mp4\"}],"
        + "\"options\":[{\"name\":\"Color\",\"values\":[\"Red\"]},{\"name\":\"Size\",\"values\":[\"L\"]}],"
        + "\"variants\":[{\"id\":\"18074999775283936348752925\",\"product_id\":\"16074999775283433032262925\",\"sku\":\"T0000000001\","
        + "\"barcode\":\"B000000001\",\"price\":\"10.11\",\"compare_at_price\":\"11.20\",\"option1\":\"Red\",\"option2\":\"L\","
        + "\"option3\":null,\"inventory_item_id\":\"7499977528863367103\",\"inventory_policy\":\"deny\",\"inventory_quantity\":12,"
        + "\"inventory_tracker\":true}]}}";

    private CommerceClient client() {
        storeToken("token-1");
        return shoplineGlobal.adapter().client(STORE);
    }

    @Test
    void theCurrencyOfAStoreIsReadOnceAndKeptForEveryClientOfTheEntry() throws Exception {
        server.enqueue(json(200, SHOP));
        server.enqueue(json(200, PRODUCT));
        server.enqueue(json(200, PRODUCT));

        Product first = client().products().get("16074999775283433032262925").block(TIMEOUT);
        Product second = shoplineGlobal.adapter().client(STORE).products().get("16074999775283433032262925").block(TIMEOUT);

        assertThat(server.getRequestCount()).isEqualTo(3);
        assertThat(takeRequest().getPath()).isEqualTo("/admin/openapi/v20260901/merchants/shop.json");
        assertThat(takeRequest().getPath()).isEqualTo("/admin/openapi/v20260901/products/16074999775283433032262925.json");
        assertThat(first.variants().get(0).price()).isEqualTo(Money.of("10.11", "USD"));
        assertThat(second.variants().get(0).compareAtPrice()).isEqualTo(Money.of("11.20", "USD"));
    }

    @Test
    void aCurrencyThatCouldNotBeReadIsAskedForAgain() {
        server.enqueue(json(403, "{\"errors\":\"no access to this store\"}"));
        server.enqueue(json(200, SHOP));
        server.enqueue(json(200, PRODUCT));
        CommerceClient client = client();

        assertThatThrownBy(() -> client.products().get("16074999775283433032262925").block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> assertThat(e.kind()).isEqualTo(ErrorKind.PERMISSION));
        assertThat(server.getRequestCount()).as("the product is not asked for without a currency").isEqualTo(1);

        assertThat(client.products().get("16074999775283433032262925").block(TIMEOUT)).isNotNull();
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    void aProductIsReadWithItsOptionNamesImagesTagsAndExtensions() {
        server.enqueue(json(200, SHOP));
        server.enqueue(json(200, PRODUCT));

        Product product = client().products().get("16074999775283433032262925").block(TIMEOUT);

        assertThat(product.status()).isEqualTo(ProductStatus.ACTIVE);
        assertThat(product.tags()).containsExactly("tag1", "tag2");
        assertThat(product.options()).containsExactly(new ProductOption("Color", List.of("Red")), new ProductOption("Size", List.of("L")));
        assertThat(product.images()).extracting("url").containsExactly("https://img.example/a.png");
        assertThat(product.createdAt()).isEqualTo(Instant.parse("2026-04-28T07:33:25Z"));
        assertThat(product.extension(ShoplineGlobalProduct.class)).contains(
            new ShoplineGlobalProduct("This is a subtitle", "S000001", "Electronic", null, "/my-product-29", "active"));
        Variant variant = product.variants().get(0);
        assertThat(variant.optionValues()).containsExactly(new OptionValue("Color", "Red"), new OptionValue("Size", "L"));
        assertThat(variant.inventoryQuantity()).isEqualTo(12);
        assertThat(variant.extension(ShoplineGlobalVariant.class)).contains(new ShoplineGlobalVariant(true, "deny", "7499977528863367103"));
    }

    @Test
    void aUnifiedProductWithItsExtensionsSurvivesTheSdksJsonForm() throws Exception {
        server.enqueue(json(200, SHOP));
        server.enqueue(json(200, PRODUCT));
        Product product = client().products().get("16074999775283433032262925").block(TIMEOUT);

        String json = runtime.mapper().writeValueAsString(product);
        Product read = runtime.mapper().readValue(json, Product.class);

        assertThat(runtime.mapper().readTree(json).path("extensions").path("shopline-global").path("subtitle").asText())
            .isEqualTo("This is a subtitle");
        assertThat(runtime.mapper().readTree(json).path("extensions").path("shopline-global").has("platform")).isFalse();
        assertThat(read).isEqualTo(product);
        assertThat(read.variants().get(0).extension(ShoplineGlobalVariant.class)).isPresent();
    }

    @Test
    void aPriceInAnotherCurrencyThanTheStoresIsRefusedBeforeTheWrite() {
        server.enqueue(json(200, SHOP));
        CreateProduct request = CreateProduct.builder().title("Linen shirt")
            .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39000", "KRW")).build()).build();

        assertThatThrownBy(() -> client().products().create(request).block(TIMEOUT))
            .isInstanceOfSatisfying(ValidationException.class, e -> {
                assertThat(e.fieldErrors()).extracting(FieldError::field).containsExactly("price");
                assertThat(e).hasMessageContaining("KRW").hasMessageContaining("USD");
            });
        assertThat(server.getRequestCount()).as("only the store was read").isEqualTo(1);
    }

    @Test
    void whatShoplineGlobalCannotTakeIsRefusedBeforeAnyRequest() {
        CommerceClient client = client();
        ShoplineGlobalProduct category = ShoplineGlobalProduct.builder().standardCategoryId("166").build();
        List<ProductOption> sixOptions = IntStream.rangeClosed(1, 6).mapToObj(i -> new ProductOption("Option " + i, List.of("x"))).toList();

        assertInvalid("ShoplineGlobalProduct.standardCategoryId",
            client.products().create(CreateProduct.builder().title("x").extension(category).build()));
        assertInvalid("status", client.products().create(CreateProduct.builder().title("x").status(ProductStatus.UNKNOWN).build()));
        assertInvalid("options", client.products().create(CreateProduct.builder().title("x").options(sixOptions).build()));
        assertInvalid("fullName", client.customers().create(CreateCustomer.builder().email("a@example.com").fullName("Dana Brown").build()));
        assertInvalid("defaultAddress", client.customers().update("4600604163",
            UpdateCustomer.builder().defaultAddress(Address.builder().city("Singapore").build()).build()));
        assertInvalid("locationId", client.inventory().set("1", "2", SetInventory.builder().quantity(7).build()));
        assertInvalid("quantity", client.inventory().set("1", "2", SetInventory.builder().locationId("3").build()));
        assertInvalid("notifyCustomer", client.fulfillments().updateTracking("1", "2",
            UpdateTracking.builder().trackingNumber("T-1").notifyCustomer(true).build()));
        assertInvalid("trackingNumber", client.fulfillments().updateTracking("1", "2", UpdateTracking.builder().build()));
        assertInvalid("trackingNumber", client.fulfillments().create("1", CreateFulfillment.builder().trackingCompany("DHL").build()));
        assertInvalid("lines.orderLineId", client.fulfillments().create("1",
            CreateFulfillment.builder().lines(List.of(new FulfillmentLine("line-a", 1))).build()));
        assertInvalid("topic", client.webhooks().subscribe(WebhookTopic.UNKNOWN, URI.create("https://app.example/webhooks")));
        assertInvalid("subscriptionId", client.webhooks().unsubscribe("not-a-number"));
        assertInvalid("address", client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, null));
        assertInvalid("topic", client.webhooks().subscribe(null, URI.create("https://app.example/webhooks")));

        // A filter the server cannot apply is not a wrong request: it is something the platform does not support
        assertThatThrownBy(() -> client.orders().list(OrderQuery.builder().status(OrderStatus.CLOSED).build()).block(TIMEOUT))
            .isInstanceOfSatisfying(UnsupportedCapabilityException.class, e -> {
                assertThat(e).hasMessageContaining("status");
                assertThat(e.capability()).isEqualTo(Capability.ORDER_LIST.name());
            });
        assertThat(client.capabilities().describe(Capability.ORDER_LIST).note()).contains("CLOSED");
        assertThat(server.getRequestCount()).isZero();
    }

    private static void assertInvalid(String field, Publisher<?> call) {
        assertThatThrownBy(() -> Flux.from(call).blockLast(TIMEOUT)).as(field)
            .isInstanceOfSatisfying(ValidationException.class,
                e -> assertThat(e.fieldErrors()).extracting(FieldError::field).containsExactly(field));
    }

    @Test
    void anOrderIsReadWithItsTotalsFromThePriceSetsAndItsLineTotalLessTheDiscounts() {
        server.enqueue(json(200, "{\"orders\":[{\"id\":\"21066966839327957070363424\",\"name\":\"TU202132481\",\"status\":\"cancelled\","
            + "\"financial_status\":\"partially_refunded\",\"fulfillment_status\":\"null\",\"currency\":\"USD\",\"note\":\"gift\","
            + "\"buyer_note\":\"Leave it at the door\",\"po_number\":\"PO-7\",\"company\":{\"id\":\"c-1\",\"location_id\":\"cl-2\"},"
            + "\"cancelled_at\":\"2024-10-30T18:07:25+08:00\",\"created_at\":\"2024-10-21T11:32:56+08:00\","
            + "\"current_total_price\":\"274.72\",\"subtotal_price\":\"200.0\",\"total_tax\":\"14.72\","
            + "\"total_shipping_price_set\":{\"shop_money\":{\"amount\":\"60.00\",\"currency_code\":\"USD\"}},"
            + "\"customer\":{\"id\":\"4600604163\"},\"email\":\"buyer@example.com\","
            + "\"line_items\":[{\"id\":\"7432\",\"product_id\":\"p-1\",\"variant_id\":\"v-1\",\"sku\":\"\",\"title\":\"Goods\",\"quantity\":3,"
            + "\"price\":\"50.00\",\"discount_allocations\":[{\"amount\":\"10.00\"},{\"amount\":\"2.50\"}]}],"
            + "\"shipping_address\":{\"first_name\":\"Fire\",\"last_name\":\"Xuan\",\"name\":\"\",\"address1\":\"9800 Fredericksburg Road\","
            + "\"city\":\"Air Force Academy\",\"province\":\"New York\",\"zip\":\"12000\",\"country_code\":\"US\",\"phone\":\"13212345678\"}}]}"));

        Order order = client().orders().get("21066966839327957070363424").block(TIMEOUT);

        assertThat(order.number()).isEqualTo("TU202132481");
        assertThat(order.status()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(order.paymentStatus()).isEqualTo(PaymentStatus.PARTIALLY_REFUNDED);
        assertThat(order.fulfillmentStatus()).isEqualTo(FulfillmentStatus.UNFULFILLED);
        assertThat(order.total()).isEqualTo(Money.of("274.72", "USD"));
        assertThat(order.shippingTotal()).isEqualTo(Money.of("60.00", "USD"));
        assertThat(order.subtotal().amount()).isEqualByComparingTo("200");
        assertThat(order.taxTotal()).isEqualTo(Money.of("14.72", "USD"));
        assertThat(order.customerId()).isEqualTo("4600604163");
        assertThat(order.cancelledAt()).isEqualTo(Instant.parse("2024-10-30T10:07:25Z"));
        assertThat(order.updatedAt()).isNull();
        assertThat(order.lines().get(0).unitPrice()).isEqualTo(Money.of("50.00", "USD"));
        assertThat(order.lines().get(0).total()).isEqualTo(Money.of("137.50", "USD"));
        assertThat(order.lines().get(0).sku()).isNull();
        assertThat(order.shippingAddress().name()).isEqualTo("Fire Xuan");
        assertThat(order.shippingAddress().postalCode()).isEqualTo("12000");
        assertThat(order.extension(ShoplineGlobalOrder.class)).contains(new ShoplineGlobalOrder("gift", "Leave it at the door",
            "PO-7", "c-1", "cl-2", "cancelled", "partially_refunded", "null"));
    }

    @Test
    void aRequestForTheNextPageOfOrdersCarriesTheCursorAndNoFilter() throws Exception {
        server.enqueue(json(200, "{\"orders\":[]}").setHeader("link",
            "<https://acme.myshopline.com/admin/openapi/v20260901/orders.json?limit=100&page_info=next-1>; rel=\"next\""));
        server.enqueue(json(200, "{\"orders\":[]}"));
        // the five other slices of the list, which the second call passes over because they are empty
        for (int i = 0; i < 5; i++) {
            server.enqueue(json(200, "{\"orders\":[]}"));
        }
        CommerceClient client = client();
        OrderQuery query = OrderQuery.builder().createdAfter(Instant.parse("2024-10-21T03:32:55Z")).status(OrderStatus.OPEN)
            .pageSize(500).build();

        String cursor = client.orders().list(query).block(TIMEOUT).nextCursor();
        assertThat(client.orders().list(query.withCursor(cursor)).block(TIMEOUT).hasNext()).isFalse();

        RecordedRequest first = takeRequest();
        assertThat(first.getRequestUrl().queryParameter("status")).isEqualTo("open");
        assertThat(first.getRequestUrl().queryParameter("created_at_min")).isEqualTo("2024-10-21T03:32:55Z");
        assertThat(first.getRequestUrl().queryParameter("limit")).as("reduced to the largest page of orders").isEqualTo("100");
        RecordedRequest second = takeRequest();
        assertThat(second.getRequestUrl().queryParameterNames()).containsExactlyInAnyOrder("limit", "page_info");
        assertThat(second.getRequestUrl().queryParameter("page_info")).isEqualTo("next-1");
        // The first request of a later slice has the filters of the query again
        RecordedRequest third = takeRequest();
        assertThat(third.getRequestUrl().queryParameter("status")).isEqualTo("open");
        assertThat(third.getRequestUrl().queryParameter("created_at_min")).isEqualTo("2024-10-21T03:32:55Z");
        assertThat(third.getRequestUrl().queryParameter("fulfillment_status")).isEqualTo("partial");
        assertThat(server.getRequestCount()).isEqualTo(7);
    }

    private static String orders(String... ids) {
        return "{\"orders\":[" + String.join(",", java.util.Arrays.stream(ids).map(id -> "{\"id\":\"" + id + "\",\"name\":\"TU-" + id
            + "\",\"status\":\"open\",\"currency\":\"USD\",\"created_at\":\"2024-10-21T11:32:56+08:00\",\"line_items\":[]}").toList()) + "]}";
    }

    /**
     * The stored specification gives {@code fulfillment_status} the default {@code unshipped} and
     * {@code hidden_order} the default {@code false}, and neither a value for "all": a list that names neither
     * leaves out every shipped and every archived order.
     */
    @Test
    void anUnfilteredOrderListReadsTheOrdersOfEveryShipmentStateArchivedOrNot() throws Exception {
        server.enqueue(json(200, orders("unshipped-1")));
        server.enqueue(json(200, orders()));
        server.enqueue(json(200, orders("shipped-1")));
        server.enqueue(json(200, orders()));
        server.enqueue(json(200, orders()));
        server.enqueue(json(200, orders("shipped-and-archived-1")));

        List<Order> all = client().orders().listAll(OrderQuery.builder().build()).collectList().block(TIMEOUT);

        assertThat(all).extracting(Order::id).containsExactly("unshipped-1", "shipped-1", "shipped-and-archived-1");
        assertThat(server.getRequestCount()).isEqualTo(6);
        List<String> asked = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            RecordedRequest request = takeRequest();
            assertThat(request.getRequestUrl().queryParameter("status")).isEqualTo("any");
            assertThat(request.getRequestUrl().queryParameter("sort_condition")).as("newest first inside each part")
                .isEqualTo("order_at:desc");
            asked.add(request.getRequestUrl().queryParameter("fulfillment_status") + " " + request.getRequestUrl().queryParameter("hidden_order"));
        }
        assertThat(asked).containsExactly("unshipped false", "partial false", "shipped false",
            "unshipped true", "partial true", "shipped true");
    }

    @Test
    void anOrderThatIsShippedAndArchivedIsFoundByItsId() throws Exception {
        for (int i = 0; i < 5; i++) {
            server.enqueue(json(200, orders()));
        }
        server.enqueue(json(200, orders("21066966839327957070363424")));

        Order order = client().orders().get("21066966839327957070363424").block(TIMEOUT);

        assertThat(order).as("the order is in the last of the six states the list is asked for").isNotNull();
        assertThat(order.id()).isEqualTo("21066966839327957070363424");
        RecordedRequest last = null;
        for (int i = 0; i < 6; i++) {
            last = takeRequest();
            assertThat(last.getRequestUrl().queryParameter("ids")).isEqualTo("21066966839327957070363424");
        }
        assertThat(last.getRequestUrl().queryParameter("fulfillment_status")).isEqualTo("shipped");
        assertThat(last.getRequestUrl().queryParameter("hidden_order")).isEqualTo("true");
    }

    @Test
    void anOrderInTheFirstStateIsFoundWithOneRequestAndAMissingOneIsEmptyAfterSix() {
        server.enqueue(json(200, orders("o-1")));
        for (int i = 0; i < 6; i++) {
            server.enqueue(json(200, orders()));
        }
        CommerceClient client = client();

        assertThat(client.orders().get("o-1").block(TIMEOUT)).isNotNull();
        assertThat(server.getRequestCount()).isEqualTo(1);
        assertThat(client.orders().get("o-missing").block(TIMEOUT)).isNull();
        assertThat(server.getRequestCount()).isEqualTo(7);
    }

    /**
     * The stored specification gives {@code combined_listing_role} of the product list the default
     * {@code child,no_role}: a list that does not name the parameter leaves out the parent products.
     */
    @Test
    void anUnfilteredProductListAsksForTheParentsOfCombinedListingsToo() throws Exception {
        server.enqueue(json(200, SHOP));
        server.enqueue(json(200, "{\"products\":[]}").setHeader("link",
            "<https://acme.myshopline.com/admin/openapi/v20260901/products/products.json?limit=50&page_info=next-1>; rel=\"next\""));
        server.enqueue(json(200, "{\"products\":[]}"));
        CommerceClient client = client();

        String cursor = client.products().list(io.github.astroryan.commerce.model.ProductQuery.builder().build()).block(TIMEOUT).nextCursor();
        client.products().list(io.github.astroryan.commerce.model.ProductQuery.builder().cursor(cursor).build()).block(TIMEOUT);

        takeRequest();
        assertThat(takeRequest().getRequestUrl().queryParameter("combined_listing_role")).isEqualTo("parent,child,no_role");
        // the cursor holds the filter
        assertThat(takeRequest().getRequestUrl().queryParameterNames()).containsExactly("page_info");
    }

    /** SHOPLINE has no value for "no refund": without {@code refund_type} a PayPal payment is refunded. */
    @Test
    void aCancellationRefundsAndMailsOnlyWhenTheRequestAsksForIt() throws Exception {
        for (int i = 0; i < 2; i++) {
            server.enqueue(json(200, "{\"order\":{\"id\":\"o-1\",\"name\":\"TU1\",\"status\":\"cancelled\",\"currency\":\"USD\","
                + "\"created_at\":\"2024-10-21T11:32:56+08:00\",\"line_items\":[]}}"));
        }
        CommerceClient client = client();

        client.orders().cancel("o-1", CancelOrder.builder().build()).block(TIMEOUT);
        client.orders().cancel("o-1", CancelOrder.builder().refund(true).notifyCustomer(true).build()).block(TIMEOUT);

        String notAsked = takeRequest().getBody().readUtf8();
        assertThat(notAsked).contains("\"refund_type\":\"Manual\"").contains("\"email\":false");
        String asked = takeRequest().getBody().readUtf8();
        assertThat(asked).contains("\"refund_type\":\"OriginalPayment Refund\"").contains("\"email\":true");
    }

    @Test
    void theInventoryOfAVariantOfAnotherProductIsNotFoundAndNothingIsWritten() {
        String variantOfAnotherProduct = "{\"variant\":{\"id\":\"v-1\",\"product_id\":\"p-other\",\"inventory_item_id\":\"i-1\","
            + "\"inventory_tracker\":true}}";
        server.enqueue(json(200, variantOfAnotherProduct));
        server.enqueue(json(200, variantOfAnotherProduct));
        CommerceClient client = client();

        // Decision 10 of 2026-12-09: the levels of a variant that is not there are NOT_FOUND, not an empty result
        // (this line asserted an empty list before)
        assertThatThrownBy(() -> client.inventory().get("p-1", "v-1").collectList().block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> assertThat(e.kind()).isEqualTo(ErrorKind.NOT_FOUND));
        assertThatThrownBy(() -> client.inventory().set("p-1", "v-1", SetInventory.builder().locationId("l-1").quantity(7).build())
            .block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, e -> assertThat(e.kind()).isEqualTo(ErrorKind.NOT_FOUND));
        assertThat(server.getRequestCount()).as("two reads of the variant, no inventory call").isEqualTo(2);
    }

    /** The example of {@code claudedocs/42-shopline-global-adapter.md}, section 5, call for call. */
    @Test
    void theCallersExampleOfTheReport() throws Exception {
        String orderPage = "{\"orders\":[{\"id\":\"%s\",\"name\":\"TU1\",\"status\":\"open\",\"currency\":\"USD\",\"po_number\":\"PO-7\","
            + "\"created_at\":\"2024-10-21T11:32:56+08:00\",\"line_items\":[]}]}";
        server.enqueue(json(200, SHOP));
        server.enqueue(json(200, PRODUCT));
        server.enqueue(json(200, orderPage.formatted("o-1")).setHeader("link",
            "<https://acme.myshopline.com/admin/openapi/v20260901/orders.json?limit=100&page_info=next-1>; rel=\"next\""));
        server.enqueue(json(200, orderPage.formatted("o-2")));
        // the partly shipped, the shipped and the archived orders: none
        for (int i = 0; i < 5; i++) {
            server.enqueue(json(200, "{\"orders\":[]}"));
        }
        server.enqueue(json(200, "{\"refunds\":[]}"));
        storeToken("token-1");
        Instant since = Instant.parse("2024-10-01T00:00:00Z");

        Commerce commerce = Commerce.of(shoplineGlobal.adapter());
        CommerceClient client = commerce.client(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme"));

        Product created = client.products().create(CreateProduct.builder()
            .title("Linen shirt")
            .descriptionHtml("<p>Washed linen.</p>")
            .status(ProductStatus.DRAFT)
            .options(List.of(new ProductOption("Size", List.of("M"))))
            .variant(CreateVariant.builder().sku("LS-01").price(Money.of("39.00", "USD"))
                .optionValues(List.of(new OptionValue("Size", "M")))
                .extension(ShoplineGlobalVariant.builder().inventoryPolicy("continue").build()).build())
            .extension(ShoplineGlobalProduct.builder().subtitle("Summer 2027").spu("LS").build())
            .build()).block(TIMEOUT);

        OrderQuery query = OrderQuery.builder().createdAfter(since).pageSize(100).build();
        List<Order> orders = new ArrayList<>();
        Page<Order> page = client.orders().list(query).block(TIMEOUT);
        orders.addAll(page.items());
        while (page.hasNext()) {
            page = client.orders().list(query.withCursor(page.nextCursor())).block(TIMEOUT);
            orders.addAll(page.items());
        }

        Order order = orders.get(0);
        String purchaseOrder = order.extension(ShoplineGlobalOrder.class).map(ShoplineGlobalOrder::poNumber).orElse(null);
        String itemId = created.variants().get(0).extension(ShoplineGlobalVariant.class).orElseThrow().inventoryItemId();

        ShoplineGlobalAdminApi api = commerce.client(order.store()).unwrap(ShoplineGlobalAdminApi.class);
        GetRefundsAssociatedWithAnOrderResponse refunds = api.orderManagement().getRefundsAssociatedWithAnOrder(
            GetRefundsAssociatedWithAnOrderRequest.builder().orderId(order.id()).build()).block(TIMEOUT);

        assertThat(orders).extracting(Order::id).containsExactly("o-1", "o-2");
        assertThat(purchaseOrder).isEqualTo("PO-7");
        assertThat(itemId).isEqualTo("7499977528863367103");
        assertThat(refunds).isNotNull();
        takeRequest();
        assertThat(runtime.mapper().readTree(takeRequest().getBody().readUtf8())).isEqualTo(runtime.mapper().readTree(
            "{\"product\":{\"title\":\"Linen shirt\",\"body_html\":\"<p>Washed linen.</p>\",\"status\":\"draft\",\"subtitle\":\"Summer 2027\","
                + "\"spu\":\"LS\",\"options\":[{\"name\":\"Size\"}],"
                + "\"variants\":[{\"sku\":\"LS-01\",\"price\":\"39.00\",\"inventory_policy\":\"continue\",\"option1\":\"M\"}]}}"));
        for (int i = 0; i < 7; i++) {
            takeRequest();
        }
        assertThat(takeRequest().getPath()).isEqualTo("/admin/openapi/v20260901/orders/o-1/refunds.json");
    }

    @Test
    void theAdapterRegistersWithCommerceAndHandsOutTheNativeClients() {
        Commerce commerce = Commerce.of(shoplineGlobal.adapter());
        CommerceClient client = commerce.client(STORE);

        assertThat(shoplineGlobal.adapter()).isSameAs(shoplineGlobal.adapter());
        assertThat(commerce.platforms()).containsExactly(Platform.SHOPLINE_GLOBAL);
        assertThat(client.store()).isEqualTo(STORE);
        assertThat(client.capabilities().supports(Capability.PRODUCT_CREATE)).isTrue();
        assertThat(client.unwrap(ShoplineGlobalAdminApi.class)).isNotNull();
        assertThat(client.unwrap(ShoplineGlobalAdminGraphQl.class)).isNotNull();
        assertThatThrownBy(() -> client.unwrap(String.class)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("ShoplineGlobalAdminApi").hasMessageContaining("ShoplineGlobalAdminGraphQl");
        // A SHOPLINE Asia store is another platform's, whatever the brand
        assertThatThrownBy(() -> shoplineGlobal.adapter().client(StoreRef.of(Platform.SHOPLINE_ASIA, "acme")))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(server.getRequestCount()).isZero();
    }
}
