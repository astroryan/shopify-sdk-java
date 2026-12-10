package io.github.astroryan.commerce.shoplineasia;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPaging;
import io.github.astroryan.commerce.shoplineasia.openapi.ShoplineAsiaOpenApi;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.GetOrderRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.GetOrdersRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.OrdersApi.UpdateOrderStatusRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.GetProductsRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.ProductsApi.SearchProductsByBodyRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.WebhooksApi.CreateWebhookRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.WebhooksApi.DeleteWebhookRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.WebhooksApi.UpdateWebhookRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CreateWebhookBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.GetOrdersResponse;
import io.github.astroryan.commerce.shoplineasia.openapi.model.GetProductsIncludeFieldsItem;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Order;
import io.github.astroryan.commerce.shoplineasia.openapi.model.OrderStatus;
import io.github.astroryan.commerce.shoplineasia.openapi.model.SearchProductsBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateOrderStatusBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.UpdateOrderStatusBodyStatus;
import io.github.astroryan.commerce.shoplineasia.openapi.model.WebhookStatus;
import io.github.astroryan.commerce.shoplineasia.openapi.model.WebhookTopicsItem;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The entry class with the generated Open API client on the real call pipeline, against a local
 * mock server. Response bodies follow the examples of the reference pages (docs, 2026-12-09); none
 * was recorded from a store.
 */
class ShoplineAsiaTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, "5e840cae77cb07003243f7c7");
    private static final String WEBHOOK = """
        {"id": "5fcf3c84d9454d0038be2f43", "format": "json", "address": "https://abc.com/webhooks", "status": "active",
         "merchant_id": "5e840cae77cb07003243f7c7", "created_at": "2020-12-08T08:42:44.034+00:00",
         "updated_at": "2020-12-08T08:42:44.034+00:00", "topics": ["order/create", "a/new_topic"]}""";

    private MockWebServer server;
    private CommerceRuntime runtime;
    private ShoplineAsiaApp app;
    private ShoplineAsia shoplineAsia;
    private ShoplineAsiaOpenApi api;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        runtime = CommerceRuntime.builder().build();
        app = ShoplineAsiaApp.builder("sdk-test-handle").clientId("client-1").clientSecret("secret-1")
            .redirectUri("https://app.example.com/oauth_callback").build();
        // The IP address: resolving the host name of the mock server can take seconds
        shoplineAsia = ShoplineAsia.create(app, runtime, "http://127.0.0.1:" + server.getPort());
        runtime.tokenStore().save(STORE, StoreToken.nonExpiring("staff-token")).block();
        api = shoplineAsia.openApi(STORE);
    }

    @AfterEach
    void tearDown() throws IOException {
        runtime.close();
        server.shutdown();
    }

    private static MockResponse json(int status, String body) {
        return new MockResponse().setResponseCode(status).setBody(body).addHeader("Content-Type", "application/json");
    }

    private static String order(String id) {
        return "{\"id\":\"" + id + "\",\"order_number\":\"2019052707260498\",\"status\":\"confirmed\","
            + "\"subtotal\":{\"cents\":1160,\"currency_symbol\":\"HK$\",\"currency_iso\":\"HKD\",\"label\":\"HK$11.60\",\"dollars\":11.6},"
            + "\"total\":{\"cents\":99999999900,\"currency_symbol\":\"NT$\",\"currency_iso\":\"TWD\",\"label\":\"NT$99,999,999,900\",\"dollars\":99999999900.0},"
            + "\"subtotal_items\":[{\"item_type\":\"Product\",\"quantity\":2,\"title_translations\":{\"en\":\"Shirt\",\"zh-hant\":\"襯衫\"}}],"
            + "\"order_delivery\":{\"status\":\"pending\",\"total\":{\"cents\":60,\"currency_iso\":\"TWD\",\"label\":\"NT$60\",\"dollars\":60.0}},"
            + "\"created_at\":\"2019-09-26T09:56:16.803+00:00\",\"a_field_of_tomorrow\":{\"x\":1}}";
    }

    @Test
    @DisplayName("GET: should send the bearer token and the User-Agent to /v1 and read the typed list")
    void getsAList() throws Exception {
        server.enqueue(json(200, "{\"items\":[" + order("5d3594c276e7ec003b7021c0") + "],"
            + "\"pagination\":{\"current_page\":1,\"per_page\":2,\"total_pages\":1,\"total_count\":1}}"));

        GetOrdersResponse page = api.orders()
            .getOrders(GetOrdersRequest.builder().previousId("5d3594c276e7ec003b7021bf").perPage(2).build()).block(TIMEOUT);

        Order order = page.getItems().get(0);
        assertThat(order.getId()).isEqualTo("5d3594c276e7ec003b7021c0");
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        assertThat(order.getSubtotal().getDollars()).isEqualByComparingTo("11.6");
        assertThat(order.getSubtotal().getCurrencyIso()).isEqualTo("HKD");
        // The documented maximum price does not fit an int
        assertThat(order.getTotal().getCents()).isEqualTo(99999999900L);
        assertThat(order.getTotal().getDollars()).isEqualByComparingTo(new BigDecimal("99999999900"));
        assertThat(order.getSubtotalItems().get(0).getTitleTranslations().getZhHant()).isEqualTo("襯衫");
        // The page types the delivery fee as a translation object; overrides.json makes it Money
        assertThat(order.getOrderDelivery().getTotal().getDollars()).isEqualByComparingTo("60");
        assertThat(page.getPagination().getPerPage()).isEqualTo(2);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getPath()).isEqualTo("/v1/orders?previous_id=5d3594c276e7ec003b7021bf&per_page=2");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer staff-token");
        assertThat(request.getHeader("User-Agent")).isEqualTo("sdk-test-handle");
    }

    @Test
    @DisplayName("GET: should repeat an array parameter under its bracketed name and encode a path value")
    void sendsArrayParametersAndPathValues() throws Exception {
        server.enqueue(json(200, "{\"items\":[]}"));
        server.enqueue(json(200, order("a/b")));
        GetProductsIncludeFieldsItem[] fields = GetProductsIncludeFieldsItem.values();

        api.products().getProducts(GetProductsRequest.builder().includeFields(List.of(fields[0], fields[1])).build()).block(TIMEOUT);
        api.orders().getOrder(GetOrderRequest.builder().id("a/b").build()).block(TIMEOUT);

        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).isEqualTo("/v1/products?include_fields%5B%5D="
            + fields[0].getValue() + "&include_fields%5B%5D=" + fields[1].getValue());
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).isEqualTo("/v1/orders/a%2Fb");
    }

    @Test
    @DisplayName("POST and PUT: should write the JSON body and read the answer, with an unknown enum value kept apart")
    void createsAndUpdates() throws Exception {
        server.enqueue(json(201, WEBHOOK));
        server.enqueue(json(200, WEBHOOK));
        CreateWebhookBody body = CreateWebhookBody.builder().address("https://abc.com/webhooks")
            .topics(List.of(WebhookTopicsItem.ORDER_CREATE)).build();

        var created = api.webhooks().createWebhook(CreateWebhookRequest.builder().body(body).build()).block(TIMEOUT);
        api.webhooks().updateWebhook(UpdateWebhookRequest.builder().id("5fcf3c84d9454d0038be2f43").body(body).build()).block(TIMEOUT);

        assertThat(created.getStatus()).isEqualTo(WebhookStatus.ACTIVE);
        assertThat(created.getTopics()).containsExactly(WebhookTopicsItem.ORDER_CREATE, WebhookTopicsItem.UNKNOWN_TO_SDK);
        RecordedRequest post = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(post.getMethod()).isEqualTo("POST");
        assertThat(post.getPath()).isEqualTo("/v1/webhooks");
        assertThat(post.getHeader("Content-Type")).startsWith("application/json");
        // Unset fields (webhook_version) are not written
        assertThat(CommerceJson.mapper().readTree(post.getBody().readUtf8()))
            .isEqualTo(CommerceJson.mapper().readTree("{\"address\":\"https://abc.com/webhooks\",\"topics\":[\"order/create\"]}"));
        RecordedRequest put = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(put.getMethod()).isEqualTo("PUT");
        assertThat(put.getPath()).isEqualTo("/v1/webhooks/5fcf3c84d9454d0038be2f43");
    }

    @Test
    @DisplayName("PATCH and DELETE: should send the status change, and complete empty on the text answer of a delete")
    void patchesAndDeletes() throws Exception {
        server.enqueue(json(200, order("5d3594c276e7ec003b7021c0")));
        server.enqueue(new MockResponse().setBody("OK").addHeader("Content-Type", "text/plain"));

        api.orders().updateOrderStatus(UpdateOrderStatusRequest.builder().id("5d3594c276e7ec003b7021c0")
            .body(UpdateOrderStatusBody.builder().status(UpdateOrderStatusBodyStatus.CONFIRMED).build()).build()).block(TIMEOUT);
        StepVerifier.create(api.webhooks().deleteWebhook(DeleteWebhookRequest.builder().id("5fcf3c84d9454d0038be2f43").build()))
            .expectComplete().verify(TIMEOUT);

        RecordedRequest patch = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(patch.getMethod()).isEqualTo("PATCH");
        assertThat(patch.getPath()).isEqualTo("/v1/orders/5d3594c276e7ec003b7021c0/status");
        assertThat(patch.getBody().readUtf8()).isEqualTo("{\"status\":\"confirmed\"}");
        RecordedRequest delete = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(delete.getMethod()).isEqualTo("DELETE");
        assertThat(delete.getPath()).isEqualTo("/v1/webhooks/5fcf3c84d9454d0038be2f43");
    }

    @Test
    @DisplayName("Should send a read again after a 502, also the search that is a POST, and never a write")
    void resendsOnlyReadsAfterAServerError() {
        server.enqueue(json(502, "{}"));
        server.enqueue(json(200, "{\"items\":[]}"));
        api.products().searchProductsByBody(SearchProductsByBodyRequest.builder().body(SearchProductsBody.builder().build()).build())
            .block(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(2);

        server.enqueue(json(502, "{\"message\":\"Unable to create\",\"code\":\"UnknownError\"}"));
        StepVerifier.create(api.webhooks().createWebhook(CreateWebhookRequest.builder().body(CreateWebhookBody.builder().build()).build()))
            .expectErrorSatisfies(error -> {
                CommerceException failure = (CommerceException) error;
                assertThat(failure.kind()).isEqualTo(ErrorKind.SERVER);
                assertThat(failure.platformCode()).isEqualTo("UnknownError");
                assertThat(failure.store()).isEqualTo(STORE);
            }).verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(3);
    }

    @Test
    @DisplayName("Should send a throttled write again: HTTP 429 with RateLimitExceeded means it was not processed")
    void resendsAThrottledWrite() {
        server.enqueue(json(429, "{\"error\":\"Rate limit exceeded for attempts to access Open API. please try again later\","
            + "\"code\":\"RateLimitExceeded\"}"));
        server.enqueue(json(201, WEBHOOK));

        var created = api.webhooks().createWebhook(CreateWebhookRequest.builder().body(CreateWebhookBody.builder().build()).build())
            .block(TIMEOUT);

        assertThat(created.getId()).isEqualTo("5fcf3c84d9454d0038be2f43");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should refresh an OAuth token rejected with 401 once, save the new pair and send the call again with it")
    void refreshesAfterA401() throws Exception {
        runtime.tokenStore().save(STORE, new StoreToken("access-1", Instant.now().plus(Duration.ofDays(90)), "refresh-1", null, Set.of()))
            .block();
        server.enqueue(json(401, "{}"));
        server.enqueue(json(200, "{\"access_token\":\"access-2\",\"token_type\":\"Bearer\",\"expires_in\":15778476,"
            + "\"refresh_token\":\"refresh-2\",\"scope\":\"orders\",\"resource_owner_id\":\"5e840cae77cb07003243f7c7\"}"));
        server.enqueue(json(200, order("5d3594c276e7ec003b7021c0")));

        api.orders().getOrder(GetOrderRequest.builder().id("5d3594c276e7ec003b7021c0").build()).block(TIMEOUT);

        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getHeader("Authorization")).isEqualTo("Bearer access-1");
        RecordedRequest refresh = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(refresh.getPath()).startsWith("/oauth/token?grant_type=refresh_token").contains("refresh_token=refresh-1");
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getHeader("Authorization")).isEqualTo("Bearer access-2");
        StoreToken saved = runtime.tokenStore().load(STORE).block();
        assertThat(saved.accessToken()).isEqualTo("access-2");
        assertThat(saved.refreshToken()).isEqualTo("refresh-2");
    }

    @Test
    @DisplayName("Should refresh an OAuth token that expires within the week before the call is sent")
    void refreshesAheadOfExpiry() throws Exception {
        runtime.tokenStore().save(STORE, new StoreToken("access-1", Instant.now().plus(Duration.ofDays(2)), "refresh-1", null, Set.of()))
            .block();
        server.enqueue(json(200, "{\"access_token\":\"access-2\",\"expires_in\":15778476,\"refresh_token\":\"refresh-2\"}"));
        server.enqueue(json(200, order("5d3594c276e7ec003b7021c0")));

        api.orders().getOrder(GetOrderRequest.builder().id("5d3594c276e7ec003b7021c0").build()).block(TIMEOUT);

        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).startsWith("/oauth/token?");
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getHeader("Authorization")).isEqualTo("Bearer access-2");
    }

    @Test
    @DisplayName("Should page a generated list by previous_id, never with page, and end on the short page")
    void pagesAGeneratedList() throws Exception {
        server.enqueue(json(200, "{\"items\":[" + order("a1") + "," + order("a2") + "]}"));
        server.enqueue(json(200, "{\"items\":[" + order("a3") + "]}"));

        List<String> ids = ShoplineAsiaPaging.all(2,
                (previousId, perPage) -> api.orders()
                    .getOrders(GetOrdersRequest.builder().previousId(previousId).perPage(perPage).build())
                    .map(GetOrdersResponse::getItems),
                Order::getId)
            .map(Order::getId).collectList().block(TIMEOUT);

        assertThat(ids).containsExactly("a1", "a2", "a3");
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).isEqualTo("/v1/orders?per_page=2");
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).isEqualTo("/v1/orders?previous_id=a2&per_page=2");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should report the merchant handle of the stored token, and fail when the token belongs to another merchant")
    void checksTheTokenAtStartUp() throws Exception {
        String info = "{\"staff\":{\"_id\":\"5ec5e201d8aedd002d744537\",\"merchant_ids\":[\"5e840cae77cb07003243f7c7\"]},"
            + "\"merchant\":{\"_id\":\"5e840cae77cb07003243f7c7\",\"email\":\"archer@shopline.com\",\"handle\":\"archertesttest\",\"name\":\"Archer Tester\"}}";
        server.enqueue(json(200, info));
        server.enqueue(json(200, info.replace("\"merchant\":{\"_id\":\"5e840cae77cb07003243f7c7\"", "\"merchant\":{\"_id\":\"58e4736a9a76f0174c000278\"")));

        assertThat(shoplineAsia.merchantHandle(STORE).block(TIMEOUT)).isEqualTo("archertesttest");
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).isEqualTo("/v1/token/info");
        StepVerifier.create(shoplineAsia.merchantHandle(STORE))
            .expectErrorSatisfies(error -> {
                assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.AUTHENTICATION);
                assertThat(error).hasMessageContaining("58e4736a9a76f0174c000278");
            }).verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should refuse a store of SHOPLINE global and name its module, and a store of another platform")
    void refusesStoresOfOtherPlatforms() {
        assertThatThrownBy(() -> shoplineAsia.openApi(StoreRef.of(Platform.SHOPLINE_ASIA, "acme.myshopline.com")))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("shopline-global");
        assertThatThrownBy(() -> shoplineAsia.openApi(StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme")))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Should keep one throttle per store: a store that used its 20 calls does not delay another")
    void throttlesPerStore() {
        StoreRef other = StoreRef.of(Platform.SHOPLINE_ASIA, "58e4736a9a76f0174c000278");
        runtime.tokenStore().save(other, StoreToken.nonExpiring("other-token")).block();
        for (int i = 0; i < 22; i++) {
            server.enqueue(json(200, "{\"items\":[]}"));
        }
        // The throttles count on a clock that stands still: the 20 calls of the first store stay inside one
        // window however long the machine takes for them, and a call that must wait can only go on in virtual
        // time. Nothing here measures the time of the machine
        ShoplineAsia frozen = ShoplineAsia.create(app, runtime, "http://127.0.0.1:" + server.getPort(), () -> 0L);
        ShoplineAsiaOpenApi first = frozen.openApi(STORE);
        for (int i = 0; i < 20; i++) {
            first.orders().getOrders(GetOrdersRequest.builder().build()).block(TIMEOUT);
        }

        // The other store has a window of its own: its call is answered without the virtual time being moved
        StepVerifier.withVirtualTime(() -> frozen.openApi(other).orders().getOrders(GetOrdersRequest.builder().build()))
            .expectSubscription()
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(21);
        // The first store's window is full: with one throttle for both stores the call above would have waited like this
        StepVerifier.withVirtualTime(() -> first.orders().getOrders(GetOrdersRequest.builder().build()))
            .expectSubscription()
            .expectNoEvent(Duration.ofMillis(999))
            .then(() -> assertThat(server.getRequestCount()).isEqualTo(21))
            .thenAwait(Duration.ofMillis(1))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(22);
    }
}
