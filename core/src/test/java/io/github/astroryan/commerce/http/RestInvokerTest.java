package io.github.astroryan.commerce.http;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.json.CommerceJson;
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
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Wire-level tests of the REST invoker against a local mock server: what is sent, how the
 * response is read, and which requests are sent again.
 */
class RestInvokerTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");

    record Product(String id, String title, BigDecimal price, String vendor) {
    }

    record ProductList(List<Product> products) {
    }

    private MockWebServer server;
    private ReactorNettyHttpTransport transport;
    private RestInvoker invoker;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        transport = new ReactorNettyHttpTransport();
        ApiCallExecutor executor = ApiCallExecutor.builder()
            .transport(transport)
            .authorizer((call, token) -> call.withHeader("Authorization", "Bearer fixed"))
            .build();
        // The IP address: resolving the host name of the mock server can take seconds
        invoker = RestInvoker.create(executor, CommerceJson.mapper(), STORE,
            "http://127.0.0.1:" + server.getPort() + "/admin/openapi/v20260901");
    }

    @AfterEach
    void tearDown() throws IOException {
        transport.close();
        server.shutdown();
    }

    private MockResponse json(String body) {
        return new MockResponse().setBody(body).addHeader("Content-Type", "application/json");
    }

    @Test
    @DisplayName("Should send path, encoded query and credentials, and return the typed body with the headers")
    void sendsRequestAndReadsTypedResponse() throws Exception {
        server.enqueue(json("{\"products\":[{\"id\":\"1\",\"title\":\"Linen shirt\",\"price\":39000.50,\"unknown\":true}]}")
            .addHeader("Link", "<https://acme.myshopline.com/next>; rel=\"next\""));

        RestCall call = RestCall.builder("GET", "/products/products.json")
            .operation("get-products")
            .queryParam("limit", 50)
            .queryParam("title", "Linen shirt & more")
            .queryParam("since_id", null)
            .build();

        StepVerifier.create(invoker.invoke(call, new TypeReference<ProductList>() { }))
            .assertNext(response -> {
                assertThat(response.status()).isEqualTo(200);
                assertThat(response.header("link")).contains("rel=\"next\"");
                assertThat(response.body().products()).hasSize(1);
                assertThat(response.body().products().get(0).title()).isEqualTo("Linen shirt");
                assertThat(response.body().products().get(0).price()).isEqualByComparingTo("39000.50");
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getPath())
            .isEqualTo("/admin/openapi/v20260901/products/products.json?limit=50&title=Linen%20shirt%20%26%20more");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer fixed");
        assertThat(request.getHeader("Accept")).isEqualTo("application/json");
        assertThat(request.getBodySize()).isZero();
    }

    @Test
    @DisplayName("Should write the body as JSON without null fields")
    void writesJsonBodyWithoutNulls() throws Exception {
        server.enqueue(json("{\"id\":\"7\",\"title\":\"Socks\"}").setResponseCode(201));

        RestCall call = RestCall.builder("POST", "/products/products.json")
            .body(new Product(null, "Socks", new BigDecimal("12.00"), null))
            .header("X-Idempotency", "abc")
            .build();

        StepVerifier.create(invoker.invoke(call, new TypeReference<Product>() { }))
            .assertNext(response -> {
                assertThat(response.status()).isEqualTo(201);
                assertThat(response.body().id()).isEqualTo("7");
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getHeader("Content-Type")).isEqualTo("application/json");
        assertThat(request.getHeader("X-Idempotency")).isEqualTo("abc");
        assertThat(request.getBody().readUtf8()).isEqualTo("{\"title\":\"Socks\",\"price\":12.00}");
    }

    @Test
    @DisplayName("Should fill and encode the path, repeat a query name per value and skip null values")
    void fillsPathTemplateAndRepeatsQueryNames() throws Exception {
        server.enqueue(json("{\"id\":\"a/b c\",\"title\":\"Linen shirt\"}"));

        RestCall call = RestCall.builder("GET", "/products/{product_id}/variants/{id}.json")
            .pathParam("product_id", "a/b c")
            .pathParam("id", 7)
            .queryParam("ids", 1)
            .queryParam("ids", 2)
            .queryParam("fields", null)
            .header("X-Request-Source", "test")
            .header("X-Absent", null)
            .build();

        StepVerifier.create(invoker.invoke(call, new TypeReference<Product>() { }))
            .assertNext(response -> assertThat(response.body().id()).isEqualTo("a/b c"))
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getPath())
            .isEqualTo("/admin/openapi/v20260901/products/a%2Fb%20c/variants/7.json?ids=1&ids=2");
        assertThat(request.getHeader("X-Request-Source")).isEqualTo("test");
        assertThat(request.getHeader("X-Absent")).isNull();
        assertThat(call.replaySafety()).isEqualTo(ReplaySafety.SAFE);
    }

    @Test
    @DisplayName("Should fail without a request when a path parameter has no value")
    void refusesUnfilledPathTemplate() {
        StepVerifier.create(invoker.invoke(RestCall.builder("GET", "/products/{product_id}.json").build(),
                new TypeReference<Product>() { }))
            .expectErrorSatisfies(error -> assertThat(error).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("/products/{product_id}.json"))
            .verify(TIMEOUT);

        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    @DisplayName("Should read no body for the type Void, even when the platform sends one")
    void readsNoBodyForVoid() {
        server.enqueue(json("{\"deleted\":true}"));

        StepVerifier.create(invoker.invoke(RestCall.builder("DELETE", "/products/1.json").build(),
                new TypeReference<Void>() { }))
            .assertNext(response -> {
                assertThat(response.status()).isEqualTo(200);
                assertThat(response.body()).isNull();
            })
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should return a response without a body as a null body")
    void readsEmptyBody() {
        server.enqueue(new MockResponse().setResponseCode(204));

        StepVerifier.create(invoker.invoke(RestCall.builder("DELETE", "/products/1.json").build(),
                new TypeReference<JsonNode>() { }))
            .assertNext(response -> {
                assertThat(response.status()).isEqualTo(204);
                assertThat(response.body()).isNull();
            })
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should send a GET again after an HTTP 5xx")
    void resendsGetAfterServerError() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json("{\"id\":\"1\",\"title\":\"Linen shirt\"}"));

        Duration elapsed = StepVerifier.create(invoker.invoke(RestCall.builder("GET", "/products/1.json").build(),
                new TypeReference<Product>() { }))
            .assertNext(response -> assertThat(response.body().title()).isEqualTo("Linen shirt"))
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(server.getRequestCount()).isEqualTo(2);
        // A lower bound only; RestClientRetryPolicyTest asserts the exact delay in virtual time
        assertThat(elapsed).isGreaterThanOrEqualTo(Duration.ofMillis(950));
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath())
            .isEqualTo(server.takeRequest(1, TimeUnit.SECONDS).getPath());
    }

    @Test
    @DisplayName("Should send a POST once when the answer is an HTTP 5xx, and pass the error on")
    void doesNotResendPostAfterServerError() throws Exception {
        // The platform may have created the product before the gateway failed
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json("{\"id\":\"2\"}"));

        StepVerifier.create(invoker.invoke(
                RestCall.builder("POST", "/products/products.json").body(new Product(null, "Socks", null, null)).build(),
                new TypeReference<Product>() { }))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(CommerceException.class);
                CommerceException failure = (CommerceException) error;
                assertThat(failure.kind()).isEqualTo(ErrorKind.SERVER);
                assertThat(failure.httpStatus()).isEqualTo(502);
                assertThat(failure.rawBody()).isEqualTo("Bad Gateway");
                assertThat(failure.store()).isEqualTo(STORE);
                assertThat(failure.platform()).isEqualTo(Platform.SHOPLINE_GLOBAL);
            })
            .verify(TIMEOUT);

        // Not a second POST: a retry would have been sent within the backoff of one second
        assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull();
        assertThat(server.takeRequest(1500, TimeUnit.MILLISECONDS)).isNull();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should send a POST again after a 429: the platform did not process it")
    void resendsPostAfterTooManyRequests() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(429).addHeader("Retry-After", "0.1"));
        server.enqueue(json("{\"id\":\"2\"}"));

        StepVerifier.create(invoker.invoke(
                RestCall.builder("POST", "/products/products.json").body(new Product(null, "Socks", null, null)).build(),
                new TypeReference<Product>() { }))
            .assertNext(response -> assertThat(response.body().id()).isEqualTo("2"))
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8())
            .isEqualTo(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8());
    }

    @Test
    @DisplayName("Should report a response that is not the expected JSON with its body")
    void reportsUnreadableResponse() {
        server.enqueue(new MockResponse().setBody("<html>maintenance</html>"));

        StepVerifier.create(invoker.invoke(RestCall.builder("GET", "/products/1.json").build(),
                new TypeReference<Product>() { }))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(CommerceException.class);
                assertThat(((CommerceException) error).rawBody()).isEqualTo("<html>maintenance</html>");
                assertThat(((CommerceException) error).httpStatus()).isEqualTo(200);
            })
            .verify(TIMEOUT);

        // A 200 response is not sent again
        assertThat(server.getRequestCount()).isEqualTo(1);
    }
}
