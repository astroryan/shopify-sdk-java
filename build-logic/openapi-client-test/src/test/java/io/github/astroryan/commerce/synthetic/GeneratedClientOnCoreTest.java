package io.github.astroryan.commerce.synthetic;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.ReactorNettyHttpTransport;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.http.RestResponse;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.observe.CallEvent;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.synthetic.v1.SyntheticApi;
import io.github.astroryan.commerce.synthetic.v1.api.AdminOrdersApi.OrdersListRequest;
import io.github.astroryan.commerce.synthetic.v1.api.CustomersApi.UpdateACustomerRequest;
import io.github.astroryan.commerce.synthetic.v1.model.UpdateACustomerBody;
import io.github.astroryan.commerce.synthetic.v1.model.UpdateACustomerResponse;
import io.github.astroryan.commerce.synthetic.v1.api.AdminOrdersApi.PostAdminOrdersRequest;
import io.github.astroryan.commerce.synthetic.v1.api.OrdersApi.ListOrdersRequest;
import io.github.astroryan.commerce.synthetic.v1.api.ProductsApi.CreateAProductRequest;
import io.github.astroryan.commerce.synthetic.v1.api.ProductsApi.DeleteAProductRequest;
import io.github.astroryan.commerce.synthetic.v1.api.ProductsApi.GetAProductRequest;
import io.github.astroryan.commerce.synthetic.v1.api.ProductsApi.GetProductsRequest;
import io.github.astroryan.commerce.synthetic.v1.model.CreateAProductBody;
import io.github.astroryan.commerce.synthetic.v1.model.CreateAProductBodyProduct;
import io.github.astroryan.commerce.synthetic.v1.model.GetAProductResponse;
import io.github.astroryan.commerce.synthetic.v1.model.GetProductsResponse;
import io.github.astroryan.commerce.synthetic.v1.model.GetProductsStatus;
import io.github.astroryan.commerce.synthetic.v1.model.OrdersListOrderStatus;
import io.github.astroryan.commerce.synthetic.v1.model.OrdersListResponse;
import io.github.astroryan.commerce.synthetic.v1.model.PostAdminOrdersBody;
import io.github.astroryan.commerce.synthetic.v1.model.PostAdminOrdersBodyRequest;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The client generated from the synthetic specification, compiled against the core and called
 * through the core's {@link RestInvoker}, pipeline and transport against a mock server. It shows
 * that the templates of {@code commerce.openapi-client} and the core's types fit, and that the
 * replay safety a generated operation carries is what the retry rule acts on.
 */
class GeneratedClientOnCoreTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.CAFE24, "acmemall");

    private final List<CallEvent> calls = new ArrayList<>();
    private MockWebServer server;
    private ReactorNettyHttpTransport transport;
    private SyntheticApi api;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        transport = new ReactorNettyHttpTransport();
        ApiCallExecutor executor = ApiCallExecutor.builder()
            .transport(transport)
            .authorizer((call, token) -> call.withHeader("Authorization", "Bearer fixed"))
            .listeners(List.of(new CommerceListener() {
                @Override
                public void onCall(CallEvent event) {
                    calls.add(event);
                }
            }))
            .build();
        // What the entry class of a platform module does for one store
        RestInvoker invoker = RestInvoker.create(executor, CommerceJson.mapper(), STORE,
            "http://127.0.0.1:" + server.getPort() + "/api/v2");
        api = new SyntheticApi(invoker);
    }

    @AfterEach
    void tearDown() throws IOException {
        transport.close();
        server.shutdown();
    }

    private static MockResponse json(String body) {
        return new MockResponse().setBody(body).addHeader("Content-Type", "application/json");
    }

    // Re-review of 2026-12-10: a model that is converted from a map or read from JSON does not pass build()
    @Test
    void aModelThatWasNotBuiltCanBeCheckedForItsRequiredMembers() {
        var mapper = CommerceJson.mapper();
        UpdateACustomerBody complete = mapper.convertValue(java.util.Map.of("email", "jon@example.com", "expected_version", 3),
            UpdateACustomerBody.class);
        UpdateACustomerBody withoutEmail = mapper.convertValue(java.util.Map.of("expected_version", 3), UpdateACustomerBody.class);
        UpdateACustomerBody withoutVersion = mapper.convertValue(java.util.Map.of("email", "jon@example.com"), UpdateACustomerBody.class);

        assertThat(complete.requireRequiredMembers()).isSameAs(complete);
        assertThatThrownBy(withoutEmail::requireRequiredMembers)
            .isInstanceOf(NullPointerException.class).hasMessageContaining("UpdateACustomerBody.email");
        assertThatThrownBy(withoutVersion::requireRequiredMembers)
            .isInstanceOf(NullPointerException.class).hasMessageContaining("UpdateACustomerBody.expectedVersion");
        // A member that is required and nullable passes with the explicit null a builder was asked for
        UpdateACustomerBody explicitNull = UpdateACustomerBody.builder().email("jon@example.com").expectedVersionSentAsNull().build();
        assertThat(explicitNull.requireRequiredMembers()).isSameAs(explicitNull);
        // and a model that holds no required member and no model has nothing to fail on
        var product = mapper.convertValue(java.util.Map.of(), CreateAProductBodyProduct.class);
        assertThat(product.requireRequiredMembers()).isSameAs(product);
    }

    // Re-review of 2026-12-10: two models that differed only in an enum value without a constant were equal,
    // although they are written back differently, and a set kept one of them
    @Test
    void twoModelsThatDifferOnlyInAnEnumValueWithoutAConstantAreNotEqual() throws Exception {
        var mapper = CommerceJson.mapper();
        String product = "{\"title\":\"Shirt\",\"status\":\"%s\"}";
        CreateAProductBodyProduct frozen = mapper.readValue(product.formatted("frozen"), CreateAProductBodyProduct.class);
        CreateAProductBodyProduct recalled = mapper.readValue(product.formatted("recalled"), CreateAProductBodyProduct.class);
        CreateAProductBodyProduct frozenAgain = mapper.readValue(product.formatted("frozen"), CreateAProductBodyProduct.class);

        assertThat(frozen.getStatus()).isEqualTo(recalled.getStatus()).isEqualTo(GetProductsStatus.UNKNOWN_TO_SDK);
        assertThat(frozen).isNotEqualTo(recalled).isEqualTo(frozenAgain).hasSameHashCodeAs(frozenAgain);
        assertThat(frozen.hashCode()).isNotEqualTo(recalled.hashCode());
        assertThat(new java.util.HashSet<>(List.of(frozen, recalled, frozenAgain))).hasSize(2);
        assertThat(mapper.writeValueAsString(frozen)).isNotEqualTo(mapper.writeValueAsString(recalled));
        // inside another model too
        assertThat(CreateAProductBody.builder().product(frozen).build()).isNotEqualTo(CreateAProductBody.builder().product(recalled).build());

        // A value with a constant: a model that was read equals one that was built, and one without the member
        CreateAProductBodyProduct active = mapper.readValue(product.formatted("active"), CreateAProductBodyProduct.class);
        assertThat(active).isEqualTo(CreateAProductBodyProduct.builder().title("Shirt").status(GetProductsStatus.ACTIVE).build())
            .hasSameHashCodeAs(CreateAProductBodyProduct.builder().title("Shirt").status(GetProductsStatus.ACTIVE).build())
            .isNotEqualTo(CreateAProductBodyProduct.builder().title("Shirt").status(GetProductsStatus.DRAFT).build())
            .isNotEqualTo(CreateAProductBodyProduct.builder().title("Shirt").build());
        assertThat(mapper.readValue("{\"title\":\"Shirt\"}", CreateAProductBodyProduct.class))
            .isEqualTo(CreateAProductBodyProduct.builder().title("Shirt").build());
    }

    @Test
    void aGeneratedReadGoesThroughThePipelineAndReturnsTheTypedBodyAndTheHeaders() throws Exception {
        server.enqueue(json("""
                {"products":[{"id":"1","title":"Shirt","status":"active","price":"10.00","unknown_field":true},
                             {"id":"2","title":"Hat","status":"frozen"}]}""")
            .addHeader("link", "<https://shop.example/products.json?page_info=abc>; rel=\"next\""));

        RestResponse<GetProductsResponse> response = api.products().getProductsWithResponse(GetProductsRequest.builder()
            .limit(2).ids(List.of("1", "2")).status(GetProductsStatus.ACTIVE).build()).block(TIMEOUT);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.header("Link")).contains("page_info=abc");
        assertThat(response.body().getProducts()).hasSize(2);
        assertThat(response.body().getProducts().get(0).getTitle()).isEqualTo("Shirt");
        // The core's mapper and the generated enum agree on a value the SDK does not know
        assertThat(response.body().getProducts().get(1).getStatus()).isEqualTo(GetProductsStatus.UNKNOWN_TO_SDK);
        // and the model keeps what the platform wrote, for a known value and for an unknown one
        assertThat(response.body().getProducts().get(0).getStatusRaw()).isEqualTo("active");
        assertThat(response.body().getProducts().get(1).getStatusRaw()).isEqualTo("frozen");
        // also through a copy of the model with the SDK's mapper, as an adapter makes it
        var copied = CommerceJson.mapper().convertValue(response.body(), GetProductsResponse.class);
        assertThat(copied.getProducts().get(1).getStatusRaw()).isEqualTo("frozen");
        assertThat(copied.getProducts().get(1).getStatus()).isEqualTo(GetProductsStatus.UNKNOWN_TO_SDK);
        assertThat(copied).isEqualTo(response.body());

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("GET");
        assertThat(request.getPath()).isEqualTo("/api/v2/products/products.json?limit=2&ids=1%2C2&status=active");
        assertThat(request.getHeader("Authorization")).isEqualTo("Bearer fixed");
        // The listener sees the operationId of the specification and the store of the invoker
        assertThat(calls).hasSize(1);
        assertThat(calls.get(0).operation()).isEqualTo("get-products");
        assertThat(calls.get(0).store()).isEqualTo(STORE);
    }

    @Test
    void pathValuesAreEncodedAndQueryValuesAreWrittenAsTheSpecificationSays() throws Exception {
        server.enqueue(json("{\"product\":{\"id\":\"a/b\",\"title\":\"Shirt\"}}"));
        server.enqueue(json("{\"orders\":[]}"));
        server.enqueue(json("{\"items\":[]}"));

        GetAProductResponse product = api.products().getAProduct(GetAProductRequest.builder().productId("a/b").build())
            .block(TIMEOUT);
        OrdersListResponse orders = api.adminOrders().ordersList(OrdersListRequest.builder()
            .startDate(LocalDate.of(2026, 12, 1)).endDate(LocalDate.of(2026, 12, 9))
            .orderStatus(OrdersListOrderStatus.N00).embed(List.of("items", "receivers")).limit(100).build()).block(TIMEOUT);
        api.orders().listOrders(ListOrdersRequest.builder().status(List.of("confirmed", "completed")).build())
            .block(TIMEOUT);

        assertThat(product.getProduct().getTitle()).isEqualTo("Shirt");
        assertThat(orders.getOrders()).isEmpty();
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).isEqualTo("/api/v2/products/a%2Fb.json");
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath()).isEqualTo(
            "/api/v2/admin/orders?start_date=2026-12-01&end_date=2026-12-09&order_status=N00&limit=100&embed=items%2Creceivers");
        // An exploded array repeats the name
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getRequestUrl().queryParameterValues("status[]"))
            .containsExactly("confirmed", "completed");
    }

    @Test
    void anOperationWhoseParametersAreAllOptionalTakesNoRequest() throws Exception {
        server.enqueue(json("{\"items\":[]}"));
        server.enqueue(json("{\"items\":[]}"));

        api.orders().listOrders(null).block(TIMEOUT);
        api.orders().listOrdersWithResponse(null).block(TIMEOUT);

        // What an empty request sends: no query at all
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getRequestUrl().querySize()).isZero();
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getRequestUrl().querySize()).isZero();
        // A path parameter has no default: without a request the operation still fails
        assertThatThrownBy(() -> api.products().getAProduct(null)).isInstanceOf(NullPointerException.class);
    }

    @Test
    void aGeneratedWriteSendsItsBodyWithTheCoresMapper() throws Exception {
        server.enqueue(json("{\"order\":{\"order_id\":\"20261209-0000012\"}}"));

        api.adminOrders().postAdminOrders(PostAdminOrdersRequest.builder()
            .body(PostAdminOrdersBody.builder().shopNo(1)
                .request(PostAdminOrdersBodyRequest.builder().memberId("m1").paymentAmount(new BigDecimal("5.50")).build())
                .build())
            .build()).block(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getHeader("Content-Type")).isEqualTo("application/json");
        // No null fields; money typed "string, format number" goes out as a JSON string
        assertThat(request.getBody().readUtf8())
            .isEqualTo("{\"shop_no\":1,\"request\":{\"member_id\":\"m1\",\"payment_amount\":\"5.50\"}}");
    }

    @Test
    void aRequestWithoutARequiredQueryValueBodyOrMemberIsNotBuilt() {
        UpdateACustomerBody body = UpdateACustomerBody.builder().email("jon@example.com").expectedVersion(3).build();

        // A required query value and a required body are checked when the request is built
        assertThatThrownBy(() -> UpdateACustomerRequest.builder().customerId("c1").body(body).build())
            .isInstanceOf(NullPointerException.class).hasMessageContaining("shopNo");
        assertThatThrownBy(() -> UpdateACustomerRequest.builder().customerId("c1").shopNo(1).build())
            .isInstanceOf(NullPointerException.class).hasMessageContaining("body");
        // A required member of the body, when the body is built
        assertThatThrownBy(() -> UpdateACustomerBody.builder().expectedVersion(3).build())
            .isInstanceOf(NullPointerException.class).hasMessageContaining("UpdateACustomerBody.email");
        // A member that is required and nullable needs a value or an explicit null: leaving it out is neither
        assertThatThrownBy(() -> UpdateACustomerBody.builder().email("jon@example.com").build())
            .isInstanceOf(NullPointerException.class).hasMessageContaining("expectedVersionSentAsNull()");
        assertThatThrownBy(() -> UpdateACustomerBody.builder().email("jon@example.com").expectedVersion(null).build())
            .isInstanceOf(NullPointerException.class);
        // An optional query value stays optional
        assertThat(UpdateACustomerRequest.builder().customerId("c1").shopNo(1).body(body).build().getNotify()).isNull();

        assertThat(server.getRequestCount()).isZero();
    }

    @Test
    void anExplicitNullIsSentAsAKeyAnUnsetMemberIsAbsentAndTheMediaTypeIsTheSpecifications() throws Exception {
        server.enqueue(json("{\"customer\":{\"id\":\"c1\"}}"));
        server.enqueue(json("{\"customer\":{\"id\":\"c1\"}}"));

        // expected_version must be on the wire, as null; nickname is set to a Java null, which leaves it out
        api.customers().updateACustomer(UpdateACustomerRequest.builder().customerId("c1").shopNo(2)
            .body(UpdateACustomerBody.builder().email("jon@example.com").nickname(null).expectedVersionSentAsNull().build())
            .build()).block(TIMEOUT);
        // nickname is cleared with an explicit null; a value given after an explicit null replaces it
        api.customers().updateACustomer(UpdateACustomerRequest.builder().customerId("c1").shopNo(2)
            .body(UpdateACustomerBody.builder().email("jon@example.com").nicknameSentAsNull()
                .expectedVersionSentAsNull().expectedVersion(7).build())
            .build()).block(TIMEOUT);

        RecordedRequest first = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(first.getMethod()).isEqualTo("PATCH");
        assertThat(first.getPath()).isEqualTo("/api/v2/customers/c1?shop_no=2");
        // The media type of the specification, not application/json
        assertThat(first.getHeader("Content-Type")).isEqualTo("application/merge-patch+json");
        assertThat(first.getHeader("Accept")).isEqualTo("application/json");
        assertThat(first.getBody().readUtf8()).isEqualTo("{\"email\":\"jon@example.com\",\"expected_version\":null}");
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8())
            .isEqualTo("{\"email\":\"jon@example.com\",\"expected_version\":7,\"nickname\":null}");
    }

    @Test
    void aGeneratedModelPrintsTheNamesOfItsMembersAndNoValue() throws Exception {
        server.enqueue(json("{\"customer\":{\"id\":\"c1\",\"email\":\"jon@example.com\",\"access_token\":\"shpat_t0ken\"}}"));
        UpdateACustomerBody body = UpdateACustomerBody.builder().email("jon@example.com").password("p4ssword")
            .expectedVersion(3).build();

        UpdateACustomerResponse response = api.customers().updateACustomer(UpdateACustomerRequest.builder()
            .customerId("c1").shopNo(2).body(body).build()).block(TIMEOUT);

        assertThat(body.toString()).isEqualTo("UpdateACustomerBody[set: email, password, expectedVersion]");
        assertThat(response.getCustomer().getAccessToken()).isEqualTo("shpat_t0ken");
        assertThat(response.toString() + response.getCustomer()).doesNotContain("shpat_t0ken", "jon@example.com")
            .contains("accessToken");
        // Two bodies that differ only in an explicit null are not equal
        assertThat(UpdateACustomerBody.builder().email("a").expectedVersionSentAsNull().build())
            .isNotEqualTo(UpdateACustomerBody.builder().email("a").expectedVersionSentAsNull().nicknameSentAsNull().build());
    }

    @Test
    void aReadAnsweredWithA5xxIsSentAgain() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json("{\"product\":{\"id\":\"1\",\"title\":\"Shirt\"}}"));

        GetAProductResponse product = api.products().getAProduct(GetAProductRequest.builder().productId("1").build())
            .block(TIMEOUT);

        assertThat(product.getProduct().getId()).isEqualTo("1");
        assertThat(server.getRequestCount()).isEqualTo(2);
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getPath())
            .isEqualTo(server.takeRequest(1, TimeUnit.SECONDS).getPath());
    }

    @Test
    void anUnsafeWriteAnsweredWithA5xxIsNotSentAgain() throws Exception {
        // The platform may have created the product before the gateway failed
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json("{\"product\":{\"id\":\"2\"}}"));

        StepVerifier.create(api.products().createAProduct(CreateAProductRequest.builder()
                .body(CreateAProductBody.builder().product(CreateAProductBodyProduct.builder().title("Shirt").build()).build())
                .build()))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(CommerceException.class);
                assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.SERVER);
                assertThat(((CommerceException) error).httpStatus()).isEqualTo(502);
                assertThat(((CommerceException) error).store()).isEqualTo(STORE);
            })
            .verify(TIMEOUT);

        // Not a second POST: a resend would have come within the backoff of one second
        assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull();
        assertThat(server.takeRequest(1500, TimeUnit.MILLISECONDS)).isNull();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    void anUnsafeWriteAnsweredWithA429IsSentAgain() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(429).addHeader("Retry-After", "0.1"));
        server.enqueue(json("{\"product\":{\"id\":\"2\"}}"));

        GetAProductResponse created = api.products().createAProduct(CreateAProductRequest.builder()
            .body(CreateAProductBody.builder().product(CreateAProductBodyProduct.builder().title("Shirt").build()).build())
            .build()).block(TIMEOUT);

        assertThat(created.getProduct().getId()).isEqualTo("2");
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    void anOperationWithoutResponseBodyCompletesEmptyWhateverThePlatformSends() {
        server.enqueue(new MockResponse().setResponseCode(204));
        server.enqueue(json("{\"deleted\":true}"));
        DeleteAProductRequest request = DeleteAProductRequest.builder().productId("1").build();

        assertThat(api.products().deleteAProduct(request).block(TIMEOUT)).isNull();
        RestResponse<Void> response = api.products().deleteAProductWithResponse(request).block(TIMEOUT);

        assertThat(response.status()).isEqualTo(200);
        assertThat(response.body()).isNull();
    }
}
