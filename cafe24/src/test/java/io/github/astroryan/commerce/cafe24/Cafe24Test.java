package io.github.astroryan.commerce.cafe24;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderOrdersApi.GetOrdersRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.OrderShipmentsApi.PutShipmentsRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.ProductProductsApi.PostProductsRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.GetOrdersResponse;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PostProductsBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PostProductsBodyRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PutShipmentsBody;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PutShipmentsBodyRequestsItem;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.PutShipmentsResponse;
import io.github.astroryan.commerce.cafe24.customer.v2026_09_01.api.CustomerOrderCustomersApi.GetCustomersOrdersRequest;
import io.github.astroryan.commerce.cafe24.http.Cafe24Urls;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.http.RestResponse;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Native calls through the entry class against a mock mall: where a request goes, what every
 * request carries, how the shop number and the write envelope are sent, and what the three APIs
 * authenticate with.
 */
class Cafe24Test {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef MALL = StoreRef.of(Platform.CAFE24, "acmemall");

    private MockWebServer server;
    private CommerceRuntime runtime;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        runtime = CommerceRuntime.builder().build();
        runtime.tokenStore().save(MALL, StoreToken.nonExpiring("mall-token")).block();
    }

    @AfterEach
    void tearDown() throws IOException {
        runtime.close();
        server.shutdown();
    }

    private Cafe24 cafe24(Cafe24App app) {
        return Cafe24.create(app, runtime, "http://127.0.0.1:" + server.getPort());
    }

    private static Cafe24App.Builder app() {
        return Cafe24App.builder().clientId("app-id").clientSecret("app-secret");
    }

    private static MockResponse json(int status, String body) {
        return new MockResponse().setResponseCode(status).setBody(body).addHeader("Content-Type", "application/json");
    }

    @Test
    void anAdminReadGoesToTheAdminPathWithTheTokenTheVersionAndTheContentType() throws Exception {
        server.enqueue(json(200, "{\"orders\":[{\"order_id\":\"20261209-0000013\",\"payment_amount\":\"30000.00\",\"paid\":\"T\"}]}"));

        GetOrdersResponse orders = cafe24(app().build()).admin(MALL).orderOrders().getOrders(GetOrdersRequest.builder()
            .shopNo(2).startDate("2026-12-01").endDate("2026-12-09").embed("items,receivers").limit(100).build()).block(TIMEOUT);

        assertThat(orders.getOrders()).hasSize(1);
        assertThat(orders.getOrders().get(0).getPaymentAmount()).isEqualTo(new BigDecimal("30000.00"));
        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getRequestUrl().encodedPath()).isEqualTo("/api/v2/admin/orders");
        assertThat(request.getRequestUrl().queryParameter("shop_no")).isEqualTo("2");
        assertThat(request.getRequestUrl().queryParameter("start_date")).isEqualTo("2026-12-01");
        assertThat(request.getRequestUrl().queryParameter("embed")).isEqualTo("items,receivers");
        assertThat(request.getRequestUrl().queryParameter("limit")).isEqualTo("100");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer mall-token");
        assertThat(request.getHeader("X-Cafe24-Api-Version")).isEqualTo("2026-09-01");
        assertThat(request.getHeader("Content-Type")).isEqualTo("application/json");
    }

    @Test
    void aWriteCarriesTheEnvelopeAndMoneyAsTheDocumentationWritesIt() throws Exception {
        server.enqueue(json(201, "{\"product\":{\"product_no\":28,\"price\":\"11000.00\"}}"));

        cafe24(app().build()).admin(MALL).productProducts().postProducts(PostProductsRequest.builder()
            .body(PostProductsBody.builder().request(PostProductsBodyRequest.builder()
                .productName("sdk-contract-shirt").supplyPrice(new BigDecimal("9000.00")).display("F").build()).build())
            .build()).block(TIMEOUT);

        RecordedRequest request = server.takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/api/v2/admin/products");
        assertThat(runtime.mapper().readTree(request.getBody().readUtf8())).isEqualTo(runtime.mapper().readTree(
            "{\"request\":{\"product_name\":\"sdk-contract-shirt\",\"supply_price\":\"9000.00\",\"display\":\"F\"}}"));
    }

    @Test
    void aBulkWriteNamesTheShopNextToTheRequestsAndAPartialSuccessShowsItsErrors() throws Exception {
        server.enqueue(json(207, """
            {"shipments":[{"shop_no":2,"order_id":"20261209-0000013","shipping_code":"D-20261209-0000013-00","status":"shipping"}],
             "errors":[{"code":422,"message":"No shipping information found. (parameter.shipping_code)"}]}"""));

        RestResponse<PutShipmentsResponse> response = cafe24(app().build()).admin(MALL).orderShipments()
            .putShipmentsWithResponse(PutShipmentsRequest.builder().body(PutShipmentsBody.builder().shopNo(2).requests(List.of(
                PutShipmentsBodyRequestsItem.builder().orderId("20261209-0000013").shippingCode("D-20261209-0000013-00").status("shipping").build(),
                PutShipmentsBodyRequestsItem.builder().orderId("20261209-0000014").shippingCode("D-missing").status("shipping").build()))
                .build()).build()).block(TIMEOUT);

        assertThat(response.status()).isEqualTo(207);
        assertThat(response.body().getShipments()).hasSize(1);
        assertThat(response.body().getErrors()).hasSize(1);
        assertThat(response.body().getErrors().get(0).getMessage()).contains("shipping_code");
        var sent = runtime.mapper().readTree(server.takeRequest().getBody().readUtf8());
        assertThat(sent.get("shop_no").asInt()).isEqualTo(2);
        assertThat(sent.get("requests")).hasSize(2);
    }

    @Test
    void theFrontApiIsCalledWithTheFrontKeyOrWithTheClientIdAlone() throws Exception {
        server.enqueue(json(200, "{\"categories\":[]}"));
        server.enqueue(json(200, "{\"categories\":[]}"));

        cafe24(app().frontApiKey("front-key").build()).front(MALL).categoryCategories().getCategories(
            io.github.astroryan.commerce.cafe24.front.v2026_09_01.api.CategoryCategoriesApi.GetCategoriesRequest.builder().build()).block(TIMEOUT);
        cafe24(app().build()).front(MALL).categoryCategories().getCategories(
            io.github.astroryan.commerce.cafe24.front.v2026_09_01.api.CategoryCategoriesApi.GetCategoriesRequest.builder().build()).block(TIMEOUT);

        RecordedRequest withKey = server.takeRequest();
        assertThat(withKey.getPath()).isEqualTo("/api/v2/categories");
        assertThat(withKey.getHeader("Authorization"))
            .isEqualTo("Basic " + Base64.getEncoder().encodeToString("app-id:front-key".getBytes()));
        assertThat(withKey.getHeader("X-Cafe24-Api-Version")).isEqualTo("2026-09-01");
        RecordedRequest withoutKey = server.takeRequest();
        assertThat(withoutKey.getHeader("Authorization")).isNull();
        assertThat(withoutKey.getHeader("X-Cafe24-Client-Id")).isEqualTo("app-id");
    }

    @Test
    void theCustomerApiIsCalledWithTheShoppersTokenNotTheMalls() throws Exception {
        server.enqueue(json(200, "{\"orders\":[]}"));

        cafe24(app().build()).customer(MALL, "shopper-token").customerOrderCustomers()
            .getCustomersOrders(GetCustomersOrdersRequest.builder().build()).block(TIMEOUT);

        RecordedRequest request = server.takeRequest();
        assertThat(request.getPath()).isEqualTo("/api/v2/customers/orders");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer shopper-token");
        assertThat(request.getHeader("X-Cafe24-Api-Version")).isEqualTo("2026-09-01");
    }

    @Test
    void a403ForAnUninstalledAppAsksForReauthorizationAndAnother403DoesNot() {
        server.enqueue(json(403, "{\"error\":{\"code\":403,\"message\":\"Uninstalled app. Please re-acquire admin consent.\"}}"));
        server.enqueue(json(403, "{\"error\":{\"code\":403,\"message\":\"No authority to access.\"}}"));
        Cafe24 cafe24 = cafe24(app().build());

        assertThatThrownBy(() -> cafe24.admin(MALL).orderOrders().getOrders(GetOrdersRequest.builder().build()).block(TIMEOUT))
            .isInstanceOfSatisfying(ReauthorizationRequiredException.class,
                failure -> assertThat(failure.httpStatus()).isEqualTo(403));
        assertThatThrownBy(() -> cafe24.admin(MALL).orderOrders().getOrders(GetOrdersRequest.builder().build()).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, failure -> assertThat(failure.kind()).isEqualTo(ErrorKind.PERMISSION));
    }

    @Test
    void aWriteAnsweredWith500IsSentOnce() {
        server.enqueue(json(500, "{\"error\":{\"code\":500,\"message\":\"A temporary server error occurs.\"}}"));

        assertThatThrownBy(() -> cafe24(app().build()).admin(MALL).productProducts().postProducts(PostProductsRequest.builder()
            .body(PostProductsBody.builder().build()).build()).block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, failure -> assertThat(failure.kind()).isEqualTo(ErrorKind.SERVER));
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void everyMallHasItsOwnHostAndAForeignStoreIsRefused() {
        Cafe24Urls urls = new Cafe24Urls(null);

        assertThat(urls.admin(MALL)).isEqualTo("https://acmemall.cafe24api.com/api/v2/admin");
        assertThat(urls.front(MALL)).isEqualTo("https://acmemall.cafe24api.com/api/v2");
        assertThat(urls.oauth(MALL, "token")).isEqualTo("https://acmemall.cafe24api.com/api/v2/oauth/token");
        assertThatThrownBy(() -> urls.admin(StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com")))
            .isInstanceOf(IllegalArgumentException.class);
        // A mall ID is a host label: nothing that could name another host
        assertThatThrownBy(() -> urls.admin(StoreRef.of(Platform.CAFE24, "evil.example/")))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
