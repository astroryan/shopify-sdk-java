package io.github.astroryan.commerce.cafe24;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.Cafe24AdminApi;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Product;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Shop;
import io.github.astroryan.commerce.cafe24.ext.Cafe24Variant;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.model.CreateVariant;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.CreateProduct;
import io.github.astroryan.commerce.model.Money;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.Product;
import io.github.astroryan.commerce.model.ProductQuery;
import io.github.astroryan.commerce.model.ProductStatus;
import io.github.astroryan.commerce.model.UpdateProduct;
import io.github.astroryan.commerce.model.UpdateVariant;
import io.github.astroryan.commerce.model.Variant;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.HttpUrl;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What is Cafe24's own in the adapter and no contract scenario shows: paging beyond the offset caps,
 * the two status flags, the variant price as a difference, the shop of a request and its currency.
 * The mock mall answers from a function of the request; the shapes are those of the documentation.
 */
class Cafe24AdapterTest {

    private static final StoreRef MALL = StoreRef.of(Platform.CAFE24, "acmemall");
    private static final Instant NOW = Instant.parse("2026-12-09T03:00:00Z");
    private static final DateTimeFormatter SEARCH_DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final Duration TIMEOUT = Duration.ofSeconds(60);

    private final ObjectMapper json = CommerceJson.mapper();
    private final List<RecordedRequest> requests = Collections.synchronizedList(new ArrayList<>());
    private MockWebServer server;
    private CommerceRuntime runtime;
    private Cafe24 cafe24;
    private CommerceClient client;
    private Function<RecordedRequest, JsonNode> mall;

    @BeforeEach
    void start() throws IOException {
        server = LocalServers.mockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                requests.add(request);
                JsonNode answer = request.getPath().startsWith("/api/v2/admin/shops") ? shops() : mall.apply(request);
                // The header a mall sends with every answer: the bucket is far from full
                return new MockResponse().setHeader("Content-Type", "application/json").setHeader("X-Api-Call-Limit", "1/40")
                    .setBody(answer.toString());
            }
        });
        server.start();
        runtime = CommerceRuntime.builder().build();
        runtime.tokenStore().save(MALL, StoreToken.nonExpiring("token")).block();
        cafe24 = Cafe24.create(Cafe24App.builder().clientId("app-id").clientSecret("app-secret").build(), runtime,
            "http://127.0.0.1:" + server.getPort(), Clock.fixed(NOW, ZoneOffset.UTC));
        client = cafe24.adapter().client(MALL);
    }

    @AfterEach
    void stop() throws IOException {
        server.shutdown();
        runtime.close();
    }

    private JsonNode shops() {
        ObjectNode answer = json.createObjectNode();
        ArrayNode shops = answer.putArray("shops");
        shops.addObject().put("shop_no", 1).put("default", "T").put("currency_code", "KRW").put("shop_name", "My Shop");
        shops.addObject().put("shop_no", 2).put("default", "F").put("currency_code", "USD").put("shop_name", "My Shop USA");
        return answer;
    }

    private ObjectNode product(int productNo, String price, String display, String selling, String additionalAmount) {
        ObjectNode product = json.createObjectNode().put("product_no", productNo).put("product_name", "Product " + productNo)
            .put("price", price).put("display", display).put("selling", selling);
        product.putArray("variants").addObject().put("variant_code", "P" + productNo + "000A")
            .put("additional_amount", additionalAmount).put("quantity", 3).put("use_inventory", "T");
        return product;
    }

    private List<RecordedRequest> sent(String pathPrefix) {
        return List.copyOf(requests).stream().filter(request -> request.getRequestUrl().encodedPath().startsWith(pathPrefix)).toList();
    }

    private JsonNode body(RecordedRequest request) throws IOException {
        return json.readTree(request.getBody().clone().readUtf8());
    }

    // --- paging beyond the caps ---

    @Test
    void anOrderSearchMovesItsDateWindowBeforeTheOffsetCapIsReached() {
        // A mall with far more orders in three months than offset 15000 and limit 1000 can reach: any
        // range longer than 20 days holds 40,000. Each range of 20 days or less holds 2,500.
        mall = request -> {
            HttpUrl url = request.getRequestUrl();
            LocalDateTime start = LocalDateTime.parse(url.queryParameter("start_date"), SEARCH_DATE);
            LocalDateTime end = LocalDateTime.parse(url.queryParameter("end_date"), SEARCH_DATE);
            boolean small = Duration.between(start, end).toDays() < 20;
            if (url.encodedPath().endsWith("/orders/count")) {
                return json.createObjectNode().put("count", small ? 2500 : 40000);
            }
            assertThat(small).as("a range that paging cannot read to its end is never listed: %s", url).isTrue();
            int offset = Integer.parseInt(url.queryParameter("offset"));
            ObjectNode answer = json.createObjectNode();
            ArrayNode orders = answer.putArray("orders");
            for (int row = offset; row < Math.min(offset + 1000, 2500); row++) {
                orders.addObject().put("order_id", url.queryParameter("end_date") + "#" + row).put("canceled", "F").put("paid", "T")
                    .put("currency", "KRW").put("order_date", "2026-12-01T10:00:00+09:00");
            }
            return answer;
        };
        OrderQuery query = OrderQuery.builder().createdAfter(NOW.minus(Duration.ofDays(80))).pageSize(5000).build();

        List<Order> orders = client.orders().listAll(query).collectList().block(TIMEOUT);

        List<RecordedRequest> lists = sent("/api/v2/admin/orders").stream()
            .filter(request -> !request.getRequestUrl().encodedPath().endsWith("/count")).toList();
        assertThat(lists).isNotEmpty().allSatisfy(request -> {
            assertThat(request.getRequestUrl().queryParameter("limit")).as("the page size is reduced to the maximum").isEqualTo("1000");
            assertThat(Integer.parseInt(request.getRequestUrl().queryParameter("offset"))).isLessThanOrEqualTo(15000);
        });
        // The windows that were listed lie end to start without a gap, from now back to createdAfter
        List<String> windows = lists.stream().map(request -> request.getRequestUrl().queryParameter("start_date") + "/"
            + request.getRequestUrl().queryParameter("end_date")).distinct().toList();
        assertThat(windows.size()).isGreaterThan(4);
        assertThat(windows.get(0)).endsWith("/2026-12-09 12:00:00");
        assertThat(windows.get(windows.size() - 1)).startsWith("2026-09-20 12:00:00/");
        for (int i = 1; i < windows.size(); i++) {
            LocalDateTime startOfNewer = LocalDateTime.parse(windows.get(i - 1).split("/")[0], SEARCH_DATE);
            LocalDateTime endOfOlder = LocalDateTime.parse(windows.get(i).split("/")[1], SEARCH_DATE);
            assertThat(endOfOlder).isEqualTo(startOfNewer.minusSeconds(1));
        }
        assertThat(orders).hasSize(windows.size() * 2500);
        assertThat(orders).extracting(Order::id).doesNotHaveDuplicates();
    }

    @Test
    void aProductListIsReadPastTheOffsetCapBecauseItPagesByProductNumber() {
        // 5,250 products: offset paging stops at offset 5000 with limit 100, which is row 5,100
        int all = 5250;
        mall = request -> {
            HttpUrl url = request.getRequestUrl();
            assertThat(url.queryParameter("offset")).as("offset in %s", url).isNull();
            int since = Integer.parseInt(url.queryParameter("since_product_no"));
            int limit = Integer.parseInt(url.queryParameter("limit"));
            ObjectNode answer = json.createObjectNode();
            ArrayNode products = answer.putArray("products");
            for (int productNo = since + 1; productNo <= Math.min(since + limit, all); productNo++) {
                products.add(product(productNo, "1000.00", "T", "T", "0.00"));
            }
            return answer;
        };

        List<Product> products = client.products().listAll(ProductQuery.builder().pageSize(100).build()).collectList().block(TIMEOUT);

        assertThat(products).hasSize(all);
        assertThat(products.get(all - 1).id()).isEqualTo("5250");
        assertThat(products).extracting(Product::id).doesNotHaveDuplicates();
    }

    // --- status, price, shop ---

    @Test
    void aProductIsActiveOnlyWhenItIsShownAndOnSale() {
        mall = request -> {
            ObjectNode answer = json.createObjectNode();
            answer.putArray("products").add(product(1, "1000.00", "T", "T", "0.00")).add(product(2, "1000.00", "T", "F", "0.00"))
                .add(product(3, "1000.00", "F", "T", "0.00")).add(product(4, "1000.00", "F", "F", "0.00"));
            return answer;
        };

        Page<Product> page = client.products().list(ProductQuery.builder().build()).block(TIMEOUT);

        assertThat(page.items()).extracting(Product::status)
            .containsExactly(ProductStatus.ACTIVE, ProductStatus.DRAFT, ProductStatus.DRAFT, ProductStatus.DRAFT);
        assertThat(page.items().get(1).extension(Cafe24Product.class)).get()
            .satisfies(extension -> assertThat(extension.display() + extension.selling()).isEqualTo("TF"));
    }

    @Test
    void aStatusIsWrittenAsBothFlagsAndAnArchiveIsRefusedBeforeAnyRequest() throws IOException {
        mall = request -> json.createObjectNode().set("product", product(7, "1000.00", "F", "F", "0.00"));

        client.products().update("7", UpdateProduct.builder().status(ProductStatus.DRAFT).build()).block(TIMEOUT);

        RecordedRequest put = sent("/api/v2/admin/products/7").get(0);
        assertThat(put.getMethod()).isEqualTo("PUT");
        assertThat(body(put)).isEqualTo(json.readTree("{\"request\":{\"display\":\"F\",\"selling\":\"F\"}}"));

        int before = requests.size();
        assertThatThrownBy(() -> client.products().update("7", UpdateProduct.builder().status(ProductStatus.ARCHIVED).build())
            .block(TIMEOUT)).isInstanceOf(ValidationException.class).hasMessageContaining("status");
        assertThat(requests).hasSize(before);
    }

    @Test
    void createWithoutSupplyPriceFailsBeforeAnyRequest() {
        mall = request -> json.createObjectNode();
        CreateProduct withoutExtension = CreateProduct.builder().title("Linen shirt").build();
        CreateProduct withoutPrice = CreateProduct.builder().title("Linen shirt")
            .extension(Cafe24Product.builder().taxType("A").build()).build();

        for (CreateProduct request : List.of(withoutExtension, withoutPrice)) {
            assertThatThrownBy(() -> client.products().create(request).block(TIMEOUT)).isInstanceOf(ValidationException.class)
                .satisfies(failure -> assertThat(((ValidationException) failure).fieldErrors()).singleElement()
                    .satisfies(error -> assertThat(error.field()).isEqualTo("Cafe24Product.supplyPrice")));
        }
        assertThat(requests).isEmpty();
    }

    @Test
    void aCreateThatWroteTheProductButNotItsSkuFailsWithTheProductsIdInsteadOfReportingSuccess() {
        CreateProduct withSku = CreateProduct.builder().title("Linen shirt")
            .extension(Cafe24Product.builder().supplyPrice(new java.math.BigDecimal("5000")).build())
            .variant(CreateVariant.builder().sku("SKU-1").price(Money.of("11000.00", "KRW")).build()).build();
        // The product is created; read back, it has no variant, then two, where the SKU would go to the one
        for (int variants : new int[] {0, 2}) {
            requests.clear();
            mall = request -> {
                ObjectNode created = product(9, "11000.00", "T", "T", "0.00");
                ArrayNode list = created.putArray("variants");
                for (int i = 0; i < variants; i++) {
                    list.addObject().put("variant_code", "P9000" + (char) ('A' + i)).put("additional_amount", "0.00");
                }
                return json.createObjectNode().set("product", created);
            };

            assertThatThrownBy(() -> client.products().create(withSku).block(TIMEOUT))
                .isInstanceOfSatisfying(CommerceException.class, failure -> {
                    assertThat(failure.kind()).isEqualTo(ErrorKind.PARTIAL_WRITE);
                    assertThat(failure.resourceId()).isEqualTo("9");
                    assertThat(failure).hasMessageContaining("Product 9 was created").hasMessageContaining("SKU")
                        .hasMessageContaining("were not written");
                });
            // The product was posted once, and no variant was written
            assertThat(requests.stream().filter(request -> request.getMethod().equals("POST")).count()).isEqualTo(1);
            assertThat(requests.stream().filter(request -> request.getMethod().equals("PUT")).count()).isZero();
        }
    }

    @Test
    void aCreateWhoseSkuWriteFailsNamesTheProductThatExists() {
        CreateProduct withSku = CreateProduct.builder().title("Linen shirt")
            .extension(Cafe24Product.builder().supplyPrice(new java.math.BigDecimal("5000")).build())
            .variant(CreateVariant.builder().sku("SKU-1").price(Money.of("11000.00", "KRW")).build()).build();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                requests.add(request);
                if (request.getMethod().equals("PUT")) {
                    return new MockResponse().setResponseCode(422).setHeader("Content-Type", "application/json")
                        .setBody("{\"error\":{\"code\":422,\"message\":\"Invalid custom_variant_code\"}}");
                }
                JsonNode answer = request.getPath().startsWith("/api/v2/admin/shops") ? shops()
                    : json.createObjectNode().set("product", product(9, "11000.00", "T", "T", "0.00"));
                return new MockResponse().setHeader("Content-Type", "application/json").setBody(answer.toString());
            }
        });

        assertThatThrownBy(() -> client.products().create(withSku).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, failure -> {
                assertThat(failure.kind()).isEqualTo(ErrorKind.PARTIAL_WRITE);
                assertThat(failure.resourceId()).isEqualTo("9");
                assertThat(failure.getCause()).isInstanceOf(CommerceException.class);
                assertThat(failure).hasMessageContaining("Product 9 was created").hasMessageContaining("Do not create it again");
            });
        assertThat(requests.stream().filter(request -> request.getMethod().equals("POST")).count()).isEqualTo(1);
    }

    @Test
    void aVariantPriceIsTheProductPricePlusItsAdditionalAmountAndIsWrittenAsTheDifference() throws IOException {
        mall = request -> {
            if (request.getMethod().equals("PUT")) {
                ObjectNode variant = json.createObjectNode().put("variant_code", "P9000A").put("additional_amount", "2000.00");
                variant.putObject("inventories").put("quantity", 3).put("use_inventory", "T");
                return json.createObjectNode().set("variant", variant);
            }
            return json.createObjectNode().set("product", product(9, "11000.00", "T", "T", "-1000.00"));
        };

        Variant read = client.variants().get("9", "P9000A").block(TIMEOUT);
        assertThat(read.price()).isEqualTo(Money.of("10000.00", "KRW"));
        assertThat(read.extension(Cafe24Variant.class)).get()
            .satisfies(extension -> assertThat(extension.additionalAmount()).isEqualByComparingTo("-1000"));

        Variant updated = client.variants().update("9", "P9000A", UpdateVariant.builder().price(Money.of("13000.00", "KRW")).build())
            .block(TIMEOUT);

        RecordedRequest put = sent("/api/v2/admin/products/9/variants/P9000A").get(0);
        assertThat(body(put)).isEqualTo(json.readTree("{\"request\":{\"additional_amount\":\"2000.00\"}}"));
        assertThat(updated.price()).isEqualTo(Money.of("13000.00", "KRW"));
        assertThat(updated.inventoryQuantity()).isEqualTo(3);

        int before = requests.size();
        assertThatThrownBy(() -> client.variants().update("9", "P9000A",
            UpdateVariant.builder().price(Money.of("10.00", "USD")).build()).block(TIMEOUT))
            .isInstanceOf(ValidationException.class).hasMessageContaining("KRW");
        assertThat(sent("/api/v2/admin/products").size()).as("nothing is written in another currency")
            .isEqualTo((int) requests.subList(0, before).stream()
                .filter(request -> request.getRequestUrl().encodedPath().startsWith("/api/v2/admin/products")).count());
    }

    @Test
    void theShopOfARequestIsSentAndGivesTheCurrencyAndTheShopsAreReadOncePerMall() throws IOException {
        mall = request -> request.getMethod().equals("GET") && request.getRequestUrl().encodedPath().endsWith("/products")
            ? json.createObjectNode().set("products", json.createArrayNode().add(product(5, "10.00", "T", "T", "0.00")))
            : json.createObjectNode().set("product", product(5, "10.00", "T", "T", "0.00"));

        Page<Product> inShopTwo = client.products().list(ProductQuery.builder().scope(Cafe24Shop.of(2)).build()).block(TIMEOUT);
        Page<Product> inDefaultShop = cafe24.adapter().client(MALL).products().list(ProductQuery.builder().build()).block(TIMEOUT);
        client.products().update("5", UpdateProduct.builder().title("Shirt").scope(Cafe24Shop.of(2)).build()).block(TIMEOUT);

        assertThat(inShopTwo.items().get(0).variants().get(0).price()).isEqualTo(Money.of("10.00", "USD"));
        assertThat(inDefaultShop.items().get(0).variants().get(0).price()).isEqualTo(Money.of("10.00", "KRW"));
        assertThat(sent("/api/v2/admin/shops")).as("one read of the shops for two clients of the mall").hasSize(1);
        List<RecordedRequest> lists = sent("/api/v2/admin/products").stream().filter(request -> request.getMethod().equals("GET")
            && request.getRequestUrl().encodedPath().endsWith("/products")).toList();
        assertThat(lists.get(0).getRequestUrl().queryParameter("shop_no")).isEqualTo("2");
        assertThat(lists.get(1).getRequestUrl().queryParameter("shop_no")).as("no scope: Cafe24's default shop").isNull();
        RecordedRequest put = sent("/api/v2/admin/products/5").get(0);
        assertThat(body(put)).isEqualTo(json.readTree("{\"shop_no\":2,\"request\":{\"product_name\":\"Shirt\"}}"));
        assertThat(sent("/api/v2/admin/products/5").get(1).getRequestUrl().queryParameter("shop_no")).isEqualTo("2");

        assertThatThrownBy(() -> client.products().list(ProductQuery.builder().scope(Cafe24Shop.of(9)).build()).block(TIMEOUT))
            .isInstanceOf(ValidationException.class).hasMessageContaining("Cafe24Shop.shopNo");
    }

    /** Question 6 of the owner's decisions: the operations that take only IDs reach another shop through a bound client. */
    @Test
    void aClientBoundToAShopSendsThatShopWhereAnOperationTakesOnlyIdsAndTheDefaultClientSendsNone() throws IOException {
        mall = request -> {
            String path = request.getRequestUrl().encodedPath();
            if (path.endsWith("/inventories")) {
                return json.createObjectNode().set("inventory", json.createObjectNode().put("quantity", 3).put("use_inventory", "T"));
            }
            if (path.endsWith("/shipments")) {
                return json.createObjectNode().set("shipments", json.createArrayNode());
            }
            if (path.startsWith("/api/v2/admin/orders/")) {
                return json.createObjectNode().set("order", json.createObjectNode().put("order_id", "20260101-0000001")
                    .put("canceled", "F").put("paid", "T").put("currency", "USD").put("order_date", "2026-12-01T10:00:00+09:00"));
            }
            return json.createObjectNode().set("product", product(5, "10.00", "T", "T", "0.00"));
        };
        CommerceClient shopTwo = cafe24.adapter(2).client(MALL);

        Product product = shopTwo.products().get("5").block(TIMEOUT);
        shopTwo.variants().list("5").collectList().block(TIMEOUT);
        shopTwo.variants().get("5", "P5000A").block(TIMEOUT);
        shopTwo.inventory().get("5", "P5000A").collectList().block(TIMEOUT);
        shopTwo.orders().get("20260101-0000001").block(TIMEOUT);
        shopTwo.fulfillments().list("20260101-0000001").collectList().block(TIMEOUT);
        shopTwo.products().delete("5").block(TIMEOUT);
        // a request without a scope is for the bound shop; a scope of its own wins
        shopTwo.products().update("5", UpdateProduct.builder().title("Shirt").build()).block(TIMEOUT);
        shopTwo.products().list(ProductQuery.builder().scope(Cafe24Shop.of(1)).build()).block(TIMEOUT);

        assertThat(product.variants().get(0).price()).as("the currency of shop 2").isEqualTo(Money.of("10.00", "USD"));
        assertThat(shopTwo.storeInfo().get().block(TIMEOUT).name()).isEqualTo("My Shop USA");
        List<RecordedRequest> ofShopTwo = List.copyOf(requests).stream()
            .filter(request -> !request.getRequestUrl().encodedPath().endsWith("/shops")).toList();
        assertThat(ofShopTwo).hasSize(10);
        for (RecordedRequest request : ofShopTwo.subList(0, 7)) {
            assertThat(request.getRequestUrl().queryParameter("shop_no")).as("%s", request.getRequestLine()).isEqualTo("2");
        }
        assertThat(body(ofShopTwo.get(7))).isEqualTo(json.readTree("{\"shop_no\":2,\"request\":{\"product_name\":\"Shirt\"}}"));
        assertThat(ofShopTwo.get(9).getRequestUrl().queryParameter("shop_no")).isEqualTo("1");

        // The default stays shop 1, which Cafe24 takes when no shop is sent
        requests.clear();
        client.products().get("5").block(TIMEOUT);
        client.orders().get("20260101-0000001").block(TIMEOUT);
        assertThat(client.storeInfo().get().block(TIMEOUT).name()).isEqualTo("My Shop");
        assertThat(List.copyOf(requests)).allSatisfy(request ->
            assertThat(request.getRequestUrl().queryParameter("shop_no")).as("%s", request.getRequestLine()).isNull());
        assertThatThrownBy(() -> cafe24.adapter(0)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void anUnfilteredOrderListStopsAtTheOpeningDateTheAppNamesInsteadOfGoingBackTo2003() {
        mall = request -> request.getRequestUrl().encodedPath().endsWith("/orders/count")
            ? json.createObjectNode().put("count", 0) : json.createObjectNode().set("orders", json.createArrayNode());
        Cafe24App opened = Cafe24App.builder().clientId("app-id").clientSecret("app-secret")
            .ordersSince(Instant.parse("2026-04-01T00:00:00Z")).build();
        CommerceClient ofApp = Cafe24.create(opened, runtime, "http://127.0.0.1:" + server.getPort(), Clock.fixed(NOW, ZoneOffset.UTC))
            .adapter().client(MALL);

        Page<Order> page = ofApp.orders().list(OrderQuery.builder().build()).block(TIMEOUT);

        assertThat(page.items()).isEmpty();
        assertThat(page.nextCursor()).isNull();
        // 2026-04-01 to 2026-12-09 is three windows of at most three months, each counted once
        List<RecordedRequest> counts = sent("/api/v2/admin/orders/count");
        assertThat(counts).hasSize(3);
        assertThat(counts.get(0).getRequestUrl().queryParameter("end_date")).isEqualTo("2026-12-09 12:00:00");
        assertThat(counts.get(2).getRequestUrl().queryParameter("start_date")).isEqualTo("2026-04-01 09:00:00");

        // Without the date the same list counts every window back to 2003
        requests.clear();
        client.orders().list(OrderQuery.builder().build()).block(TIMEOUT);
        assertThat(sent("/api/v2/admin/orders/count").size()).isGreaterThan(90);
    }

    @Test
    void aCancellationAsksThePaymentGatewayToCancelOnlyWhenARefundIsAskedFor() throws IOException {
        mall = request -> request.getMethod().equals("POST") ? json.createObjectNode()
            : json.createObjectNode().set("order", json.createObjectNode().put("order_id", "20260101-0000001")
                .put("canceled", "T").put("paid", "T").put("currency", "KRW").put("order_date", "2026-12-01T10:00:00+09:00"));

        client.orders().cancel("20260101-0000001", CancelOrder.builder().build()).block(TIMEOUT);
        client.orders().cancel("20260101-0000001", CancelOrder.builder().refund(false).build()).block(TIMEOUT);
        client.orders().cancel("20260101-0000001", CancelOrder.builder().refund(true).build()).block(TIMEOUT);

        List<RecordedRequest> posts = List.copyOf(requests).stream().filter(request -> request.getMethod().equals("POST")).toList();
        assertThat(posts).hasSize(3);
        assertThat(body(posts.get(0)).path("request").path("payment_gateway_cancel").asText()).isEqualTo("F");
        assertThat(body(posts.get(1)).path("request").path("payment_gateway_cancel").asText()).isEqualTo("F");
        assertThat(body(posts.get(2)).path("request").path("payment_gateway_cancel").asText()).isEqualTo("T");
    }

    @Test
    void anEntityWithItsExtensionSurvivesTheSdkJsonAndTheNativeClientIsReached() throws IOException {
        mall = request -> json.createObjectNode().set("product", product(9, "11000.00", "T", "T", "0.00")
            .put("supply_price", "9000.00").put("product_code", "P000000T"));

        Product product = client.products().get("9").block(TIMEOUT);
        Product read = json.readValue(json.writeValueAsString(product), Product.class);

        assertThat(json.valueToTree(product).path("extensions").path("cafe24").path("supplyPrice").asText()).isEqualTo("9000.00");
        assertThat(read.extension(Cafe24Product.class)).get().isEqualTo(product.extension(Cafe24Product.class).orElseThrow());
        assertThat(read.extension(Cafe24Product.class).orElseThrow().productCode()).isEqualTo("P000000T");
        assertThat(read.variants().get(0).extension(Cafe24Variant.class)).isPresent();
        assertThat(client.unwrap(Cafe24AdminApi.class)).isNotNull();
        assertThatThrownBy(() -> client.unwrap(String.class)).isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("Cafe24AdminApi");
        assertThat(new BigDecimal("9000.00")).isEqualByComparingTo(read.extension(Cafe24Product.class).orElseThrow().supplyPrice());
    }
}
