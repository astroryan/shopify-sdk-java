package io.github.astroryan.commerce.synthetic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.astroryan.commerce.http.ReplaySafety;
import io.github.astroryan.commerce.http.RestResponse;
import io.github.astroryan.commerce.synthetic.v1.SyntheticApi;
import io.github.astroryan.commerce.synthetic.v1.api.AdminOrdersApi.OrdersListRequest;
import io.github.astroryan.commerce.synthetic.v1.api.AdminOrdersApi.PostAdminOrdersRequest;
import io.github.astroryan.commerce.synthetic.v1.api.FrontApi.FrontProductGetRequest;
import io.github.astroryan.commerce.synthetic.v1.api.OrdersApi.GetOrdersByIdRequest;
import io.github.astroryan.commerce.synthetic.v1.api.OrdersApi.ListOrdersRequest;
import io.github.astroryan.commerce.synthetic.v1.api.OrdersApi.PostOrdersRequest;
import io.github.astroryan.commerce.synthetic.v1.api.ProductsApi.CreateAProductRequest;
import io.github.astroryan.commerce.synthetic.v1.api.ProductsApi.DeleteAProductRequest;
import io.github.astroryan.commerce.synthetic.v1.api.ProductsApi.GetAProductRequest;
import io.github.astroryan.commerce.synthetic.v1.api.ProductsApi.GetProductsRequest;
import io.github.astroryan.commerce.synthetic.v1.model.CreateAProductBody;
import io.github.astroryan.commerce.synthetic.v1.model.CreateAProductBodyProduct;
import io.github.astroryan.commerce.synthetic.v1.model.FrontProductGetResponse;
import io.github.astroryan.commerce.synthetic.v1.model.GetAProductResponse;
import io.github.astroryan.commerce.synthetic.v1.model.GetAProductResponseProduct;
import io.github.astroryan.commerce.synthetic.v1.model.GetOrdersResponse;
import io.github.astroryan.commerce.synthetic.v1.model.GetProductsResponse;
import io.github.astroryan.commerce.synthetic.v1.model.GetProductsStatus;
import io.github.astroryan.commerce.synthetic.v1.model.Order;
import io.github.astroryan.commerce.synthetic.v1.model.OrderCustomer;
import io.github.astroryan.commerce.synthetic.v1.model.OrderOrderItemsItem;
import io.github.astroryan.commerce.synthetic.v1.model.OrderStatus;
import io.github.astroryan.commerce.synthetic.v1.model.OrdersListOrderStatus;
import io.github.astroryan.commerce.synthetic.v1.model.OrdersListResponse;
import io.github.astroryan.commerce.synthetic.v1.model.OrdersListResponseOrdersItem;
import io.github.astroryan.commerce.synthetic.v1.model.PostAdminOrdersBody;
import io.github.astroryan.commerce.synthetic.v1.model.PostAdminOrdersBodyRequest;
import io.github.astroryan.commerce.synthetic.v1.model.PostAdminOrdersResponse;
import io.github.astroryan.commerce.synthetic.v1.model.PostOrdersBody;
import io.github.astroryan.commerce.synthetic.v1.model.PostOrdersBodyOrder;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** Calls the client generated from the synthetic specification against a mock server, through an invoker. */
class SyntheticClientTest {

    private final ObjectMapper mapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    private MockWebServer server;
    private HttpRestInvoker invoker;
    private SyntheticApi api;

    @BeforeEach
    void start() throws Exception {
        server = LocalServers.mockWebServer();
        server.start();
        String baseUrl = server.url("/").toString();
        invoker = new HttpRestInvoker(baseUrl.substring(0, baseUrl.length() - 1), mapper);
        api = new SyntheticApi(invoker);
    }

    @AfterEach
    void stop() throws Exception {
        server.shutdown();
    }

    private void enqueueJson(String body) {
        server.enqueue(new MockResponse().setBody(body).addHeader("Content-Type", "application/json"));
    }

    @Test
    void aMethodReturnsTheTypedResponseAndItsHeaders() throws Exception {
        server.enqueue(new MockResponse()
                .addHeader("Content-Type", "application/json")
                .addHeader("link", "<https://shop.example/products.json?page_info=abc>; rel=\"next\"")
                .addHeader("traceId", "trace-1")
                .setBody("""
                        {"products":[
                          {"id":"1","title":"Shirt","status":"active","price":"10.00","created_at":"2026-12-09T10:00:00+08:00",
                           "tags":["a","b"],"options":{"size":"M"},"variants":[{"id":"v1","sku":"S-1","inventory_quantity":3}],
                           "a_field_the_specification_does_not_know":true},
                          {"id":"2","title":"Hat","status":"frozen"}
                        ]}"""));

        RestResponse<GetProductsResponse> response = api.products().getProductsWithResponse(GetProductsRequest.builder()
                .limit(2).ids(List.of("1", "2")).status(GetProductsStatus.ACTIVE).build()).block();

        assertEquals(200, response.status());
        assertEquals(List.of("<https://shop.example/products.json?page_info=abc>; rel=\"next\""), response.headers().get("link"));
        assertEquals(List.of("trace-1"), response.headers().get("traceid"));
        List<GetAProductResponseProduct> products = response.body().getProducts();
        assertEquals(2, products.size());
        assertEquals("Shirt", products.get(0).getTitle());
        assertEquals(GetProductsStatus.ACTIVE, products.get(0).getStatus());
        assertEquals(OffsetDateTime.parse("2026-12-09T10:00:00+08:00").toInstant(), products.get(0).getCreatedAt().toInstant());
        assertEquals(List.of("a", "b"), products.get(0).getTags());
        assertEquals(Map.of("size", "M"), products.get(0).getOptions());
        assertEquals(Integer.valueOf(3), products.get(0).getVariants().get(0).getInventoryQuantity());
        assertEquals(GetProductsStatus.UNKNOWN_TO_SDK, products.get(1).getStatus());

        RecordedRequest request = server.takeRequest();
        assertEquals("GET", request.getMethod());
        assertEquals("/products/products.json?limit=2&ids=1%2C2&status=active", request.getPath());
        assertNull(request.getHeader("Authorization"));
        assertEquals("get-products", invoker.calls.get(0).operation());
        assertEquals(ReplaySafety.SAFE, invoker.calls.get(0).replaySafety());
    }

    @Test
    void theMethodWithoutResponseReturnsOnlyTheBody() {
        enqueueJson("{\"product\":{\"id\":\"a/b\",\"title\":\"Shirt\"}}");

        GetAProductResponse response = api.products().getAProduct(GetAProductRequest.builder().productId("a/b").build()).block();

        // the same class as the element of the list: the three inline product schemas were merged
        GetAProductResponseProduct product = response.getProduct();
        assertEquals("Shirt", product.getTitle());
        assertEquals("/products/a%2Fb.json", takeRequest().getPath());
    }

    @Test
    void aListTypedAsObjectIsReadAsAListAndMoneyAsBigDecimal() throws Exception {
        enqueueJson("""
                {"orders":[{"shop_no":1,"order_id":"20261209-0000011","payment_amount":"1100.00","paid":"T",
                            "items":[{"item_no":1,"product_price":"1000.00","quantity":2}]}]}""");

        OrdersListResponse response = api.adminOrders().ordersList(OrdersListRequest.builder()
                .startDate(LocalDate.of(2026, 12, 1)).endDate(LocalDate.of(2026, 12, 9))
                .orderStatus(OrdersListOrderStatus.N00).embed(List.of("items", "receivers")).limit(100).build()).block();

        List<OrdersListResponseOrdersItem> orders = response.getOrders();
        assertEquals(1, orders.size());
        assertEquals(new BigDecimal("1100.00"), orders.get(0).getPaymentAmount());
        assertEquals("T", orders.get(0).getPaid());
        assertEquals(new BigDecimal("1000.00"), orders.get(0).getItems().get(0).getProductPrice());
        assertEquals("/admin/orders?start_date=2026-12-01&end_date=2026-12-09&order_status=N00&limit=100&embed=items%2Creceivers",
                takeRequest().getPath());
        // money goes back as it came: a JSON string
        assertEquals("{\"shop_no\":1,\"order_id\":\"20261209-0000011\",\"payment_amount\":\"1100.00\",\"paid\":\"T\","
                + "\"items\":[{\"item_no\":1,\"product_price\":\"1000.00\",\"quantity\":2}]}", mapper.writeValueAsString(orders.get(0)));
    }

    @Test
    void headerParametersOfThePipelineAreNotRequestParameters() {
        List<String> setters = Arrays.stream(OrdersListRequest.Builder.class.getDeclaredMethods()).map(Method::getName).sorted().toList();

        assertEquals(List.of("build", "embed", "endDate", "limit", "orderStatus", "startDate"), setters);
    }

    @Test
    void aWriteSendsTheBodyWithoutNullFieldsAndIsNotReplaySafe() {
        enqueueJson("{\"product\":{\"id\":\"1\",\"title\":\"Shirt\"}}");

        GetAProductResponse created = api.products().createAProduct(CreateAProductRequest.builder()
                .body(CreateAProductBody.builder().product(CreateAProductBodyProduct.builder().title("Shirt").build()).build())
                .build()).block();

        assertEquals("1", created.getProduct().getId());
        RecordedRequest request = takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/products/products.json", request.getPath());
        assertEquals("{\"product\":{\"title\":\"Shirt\"}}", request.getBody().readUtf8());
        assertEquals(ReplaySafety.UNSAFE, invoker.calls.get(0).replaySafety());
        assertEquals("create-a-product", invoker.calls.get(0).operation());
    }

    @Test
    void anOperationWithoutResponseBodyCompletesEmpty() {
        server.enqueue(new MockResponse());
        server.enqueue(new MockResponse());
        DeleteAProductRequest request = DeleteAProductRequest.builder().productId("1").build();

        assertNull(api.products().deleteAProduct(request).block());
        RestResponse<Void> response = api.products().deleteAProductWithResponse(request).block();

        assertEquals(200, response.status());
        assertNull(response.body());
        assertEquals("DELETE", takeRequest().getMethod());
    }

    @Test
    void aMissingPathParameterFailsBeforeAnyRequest() {
        assertThrows(NullPointerException.class, () -> GetAProductRequest.builder().build());
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void anExplodedArrayRepeatsTheParameterAndNamedSchemasAreShared() {
        enqueueJson("""
                {"items":[{"id":"o1","status":"confirmed","is_paid":"false",
                           "total":{"cents":1000,"currency_iso":"TWD","dollars":10.0},
                           "customer":{"id":"c1","email":"a@example.com"},
                           "order_items":[{"sku":"S-1","quantity":1,"item_price":{"cents":1000,"currency_iso":"TWD","dollars":10.0}}]}],
                 "pagination":{"current_page":1,"per_page":50,"total_count":1}}""");

        GetOrdersResponse response = api.orders().listOrders(ListOrdersRequest.builder()
                .previousId("o0").status(List.of("confirmed", "completed")).build()).block();

        Order order = response.getItems().get(0);
        assertEquals(OrderStatus.CONFIRMED, order.getStatus());
        assertFalse(order.getIsPaid());
        assertEquals(new BigDecimal("10.0"), order.getTotal().getDollars());
        assertEquals("a@example.com", order.getCustomer().getEmail());
        assertEquals(Integer.valueOf(50), response.getPagination().getPerPage());
        RecordedRequest request = takeRequest();
        assertEquals(List.of("confirmed", "completed"), request.getRequestUrl().queryParameterValues("status[]"));
        assertEquals("o0", request.getRequestUrl().queryParameter("previous_id"));
    }

    @Test
    void anOperationWithoutOperationIdIsNamedFromMethodAndPath() {
        enqueueJson("{\"id\":\"o1\"}");
        enqueueJson("{\"id\":\"o2\"}");

        Order read = api.orders().getOrdersById(GetOrdersByIdRequest.builder().id("o1").build()).block();
        // the inline customer and item of the request are the classes of the named Order schema
        Order created = api.orders().postOrders(PostOrdersRequest.builder().body(PostOrdersBody.builder()
                .order(PostOrdersBodyOrder.builder()
                        .customer(OrderCustomer.builder().email("a@example.com").build())
                        .orderItems(List.of(OrderOrderItemsItem.builder().sku("S-1").quantity(1).build()))
                        .build())
                .build()).build()).block();

        assertEquals("o1", read.getId());
        assertEquals("o2", created.getId());
        assertEquals("/orders/o1", takeRequest().getPath());
        assertEquals("{\"order\":{\"customer\":{\"email\":\"a@example.com\"},\"order_items\":[{\"sku\":\"S-1\",\"quantity\":1}]}}",
                takeRequest().getBody().readUtf8());
        assertEquals("postOrders", invoker.calls.get(1).operation());
    }

    @Test
    void anOperationAddedInOverridesIsGeneratedLikeAnyOther() {
        enqueueJson("{\"order\":{\"order_id\":\"20261209-0000012\"}}");

        PostAdminOrdersResponse response = api.adminOrders().postAdminOrders(PostAdminOrdersRequest.builder()
                .body(PostAdminOrdersBody.builder().shopNo(1)
                        .request(PostAdminOrdersBodyRequest.builder().memberId("m1").paymentAmount(new BigDecimal("5.50")).build())
                        .build())
                .build()).block();

        assertEquals("20261209-0000012", response.getOrder().getOrderId());
        assertEquals("{\"shop_no\":1,\"request\":{\"member_id\":\"m1\",\"payment_amount\":\"5.50\"}}", takeRequest().getBody().readUtf8());
    }

    @Test
    void aFrontOperationReadsItsPriceAsBigDecimal() {
        enqueueJson("{\"product\":{\"product_no\":7,\"product_name\":\"Shirt\",\"price\":\"1000.00\",\"display\":\"T\"}}");

        FrontProductGetResponse response = api.front().frontProductGet(FrontProductGetRequest.builder().productNo(7).shopNo(2).build()).block();

        assertEquals(new BigDecimal("1000.00"), response.getProduct().getPrice());
        assertEquals("/front/products/7?shop_no=2", takeRequest().getPath());
    }

    private RecordedRequest takeRequest() {
        try {
            return server.takeRequest();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
