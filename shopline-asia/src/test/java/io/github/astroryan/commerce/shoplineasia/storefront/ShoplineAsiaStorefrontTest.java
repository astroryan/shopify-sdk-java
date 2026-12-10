package io.github.astroryan.commerce.shoplineasia.storefront;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.shoplineasia.storefront.admin.model.StorefrontToken;
import io.github.astroryan.commerce.shoplineasia.storefront.api.CartsApi.ExchangeCartRequest;
import io.github.astroryan.commerce.shoplineasia.storefront.api.CartsApi.PrepareCartRequest;
import io.github.astroryan.commerce.shoplineasia.storefront.model.ExchangeCartBody;
import io.github.astroryan.commerce.shoplineasia.storefront.model.ExchangeCartResponse;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The two clients generated from the Storefront section of the documentation, against a local mock
 * server. Bodies follow the examples of the reference pages (docs, 2026-12-09).
 */
class ShoplineAsiaStorefrontTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, "61adc919065f7e0028cc8a27");

    private MockWebServer server;
    private CommerceRuntime runtime;
    private ShoplineAsia shoplineAsia;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        runtime = CommerceRuntime.builder().build();
        shoplineAsia = ShoplineAsia.create(ShoplineAsiaApp.builder("sdk-test-handle").build(), runtime,
            "http://127.0.0.1:" + server.getPort());
        runtime.tokenStore().save(STORE, StoreToken.nonExpiring("open-api-token")).block();
    }

    @AfterEach
    void tearDown() throws IOException {
        runtime.close();
        server.shutdown();
    }

    private static MockResponse json(String body) {
        return new MockResponse().setBody(body).addHeader("Content-Type", "application/json");
    }

    @Test
    @DisplayName("Should manage storefront tokens on the Open API with the store's bearer token")
    void managesStorefrontTokensOnTheOpenApi() throws Exception {
        server.enqueue(json("{\"items\":[{\"id\":\"66f0f0a5c4e1d2000a3b1c2d\",\"token\":\"sf-token-1\"}]}"));

        var tokens = shoplineAsia.storefrontAdmin(STORE).storefrontTokens().getStorefrontTokens().block(TIMEOUT);

        StorefrontToken token = tokens.getItems().get(0);
        assertThat(token.getToken()).isEqualTo("sf-token-1");
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getPath()).isEqualTo("/v1/storefront_tokens");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer open-api-token");
        assertThat(request.getHeader("User-Agent")).isEqualTo("sdk-test-handle");
    }

    @Test
    @DisplayName("Should call the Storefront API with the storefront token only for a guest, and without the Open API token")
    void callsTheStorefrontAsAGuest() throws Exception {
        server.enqueue(json("{\"data\":{\"merchant_id\":\"61adc919065f7e0028cc8a27\",\"id\":\"298f1d18e7914500b9c6328c4720d38e\"},"
            + "\"trace_id\":\"t-1\"}").addHeader("x-shopline-api-version", "v1"));

        ExchangeCartResponse cart = shoplineAsia.storefront(STORE, "acme", "sf-token-1", null).carts()
            .exchangeCart(ExchangeCartRequest.builder()
                .body(ExchangeCartBody.builder().ownerId("30b720ab8f86a0ebb56a324fe6d4992a").ownerType("Guest").build()).build())
            .block(TIMEOUT);

        assertThat(cart.getData().getId()).isEqualTo("298f1d18e7914500b9c6328c4720d38e");
        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/storefront-api/v1/carts/exchange");
        assertThat(request.getHeader("X-Storefront-Token")).isEqualTo("sf-token-1");
        assertThat(request.getHeader("X-Customer-Token")).isNull();
        assertThat(request.getHeader("Authorization")).isNull();
        assertThat(request.getBody().readUtf8()).isEqualTo("{\"owner_id\":\"30b720ab8f86a0ebb56a324fe6d4992a\",\"owner_type\":\"Guest\"}");
    }

    @Test
    @DisplayName("Should add the customer token for a logged-in customer, next to the operation's own header")
    void callsTheStorefrontAsACustomer() throws Exception {
        server.enqueue(json("{\"data\":{}}"));

        shoplineAsia.storefront(STORE, "acme", "sf-token-1", "customer-token-1").carts()
            .prepareCart(PrepareCartRequest.builder().cartId("298f1d18e7914500b9c6328c4720d38e").locale("zh-hant").build())
            .block(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getPath()).isEqualTo("/storefront-api/v1/carts/298f1d18e7914500b9c6328c4720d38e/prepare");
        assertThat(request.getHeader("X-Storefront-Token")).isEqualTo("sf-token-1");
        assertThat(request.getHeader("X-Customer-Token")).isEqualTo("customer-token-1");
        assertThat(request.getHeader("locale")).isEqualTo("zh-hant");
    }

    @Test
    @DisplayName("Should refuse a handle that is not the first part of a store address")
    void refusesAHandleThatIsNotOne() {
        assertThatThrownBy(() -> shoplineAsia.storefront(STORE, "acme.shoplineapp.com", "sf-token-1", null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> shoplineAsia.storefront(STORE, "evil.example/x", "sf-token-1", null))
            .isInstanceOf(IllegalArgumentException.class);
    }
}
