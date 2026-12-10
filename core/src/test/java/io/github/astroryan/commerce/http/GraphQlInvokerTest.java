package io.github.astroryan.commerce.http;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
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
import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Wire-level tests of the GraphQL invoker against a local mock server.
 */
class GraphQlInvokerTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com");
    private static final String OK_BODY = "{\"data\":{\"shop\":{\"name\":\"Test Shop\"}},\"extensions\":{\"cost\":{\"requestedQueryCost\":1}}}";
    private static final String PRODUCT_CREATE = """
        mutation productCreate($product: ProductCreateInput!) {
            productCreate(product: $product) { product { id } userErrors { field message } }
        }
        """;

    private final ObjectMapper mapper = CommerceJson.mapper();
    private MockWebServer server;
    private ReactorNettyHttpTransport transport;
    private GraphQlInvoker invoker;

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        transport = new ReactorNettyHttpTransport();
        ApiCallExecutor executor = ApiCallExecutor.builder()
            .transport(transport)
            .authorizer((call, token) -> call.withHeader("X-Shopify-Access-Token", "token"))
            .build();
        // The IP address: resolving the host name of the mock server can take seconds
        invoker = new GraphQlInvoker(executor, mapper,
            store -> URI.create("http://127.0.0.1:" + server.getPort() + "/admin/api/2026-10/graphql.json"));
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
    @DisplayName("Should post document and variables as JSON and return the parts of the response")
    void postsDocumentAndVariables() throws Exception {
        server.enqueue(json(OK_BODY));
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", "gid://shopify/Product/1");
        // An explicit null in the variables is sent: that is how a raw call clears a field
        variables.put("title", null);

        StepVerifier.create(invoker.invoke(GraphQlCall.raw(STORE, "query($id: ID!) { shop { name } }", variables)))
            .assertNext(result -> {
                assertThat(result.data().path("shop").path("name").asText()).isEqualTo("Test Shop");
                assertThat(result.errors()).isNull();
                assertThat(result.extensions().path("cost").path("requestedQueryCost").asInt()).isEqualTo(1);
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = server.takeRequest(1, TimeUnit.SECONDS);
        assertThat(request.getMethod()).isEqualTo("POST");
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/graphql.json");
        assertThat(request.getHeader("Content-Type")).isEqualTo("application/json");
        assertThat(request.getHeader("X-Shopify-Access-Token")).isEqualTo("token");
        JsonNode body = mapper.readTree(request.getBody().readUtf8());
        assertThat(body.path("query").asText()).isEqualTo("query($id: ID!) { shop { name } }");
        assertThat(body.path("variables").path("id").asText()).isEqualTo("gid://shopify/Product/1");
        assertThat(body.path("variables").has("title")).isTrue();
        assertThat(body.path("variables").path("title").isNull()).isTrue();
        assertThat(body.has("operationName")).isFalse();
    }

    @Test
    @DisplayName("Should send a query again when the answer is a 502")
    void retriesQueryAfterServerError() {
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json(OK_BODY));

        StepVerifier.create(invoker.invoke(GraphQlCall.raw(STORE, "query { shop { name } }", null)))
            .assertNext(result -> assertThat(result.data().path("shop").path("name").asText()).isEqualTo("Test Shop"))
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should send a raw mutation once when the answer is a 502, and pass the error on")
    void doesNotReplayMutationAfterServerError() throws InterruptedException {
        server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
        server.enqueue(json("{\"data\":{\"productCreate\":{\"product\":{\"id\":\"gid://shopify/Product/2\"},\"userErrors\":[]}}}"));

        StepVerifier.create(invoker.invoke(GraphQlCall.raw(STORE, PRODUCT_CREATE, Map.of("product", Map.of("title", "Socks")))))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(CommerceException.class);
                assertThat(((CommerceException) error).httpStatus()).isEqualTo(502);
            })
            .verify(TIMEOUT);

        assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull();
        assertThat(server.takeRequest(1500, TimeUnit.MILLISECONDS)).isNull();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should send a mutation again after a 502 when the generated operation says it is safe")
    void replaysMutationMarkedSafe() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(502));
        server.enqueue(json("{\"data\":{\"productCreate\":{\"product\":{\"id\":\"gid://shopify/Product/2\"}}}}"));
        GraphQlCall call = new GraphQlCall(STORE, "productCreate", PRODUCT_CREATE,
            Map.of("product", Map.of("title", "Socks")), "productCreate", ReplaySafety.SAFE);

        StepVerifier.create(invoker.invoke(call))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(server.getRequestCount()).isEqualTo(2);
        String first = server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8();
        assertThat(first).contains("\"operationName\":\"productCreate\"");
        // The resend is the same request
        assertThat(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8()).isEqualTo(first);
    }

    private GraphQlInvoker invokerOfASchemaWithKeys() {
        ApiCallExecutor executor = ApiCallExecutor.builder().transport(transport).authorizer((call, token) -> call).build();
        return new GraphQlInvoker(executor, mapper,
            store -> URI.create("http://127.0.0.1:" + server.getPort() + "/admin/api/2026-10/graphql.json"),
            new GraphQlIdempotency("idempotent", Set.of("inventoryAdjustQuantities"), null, Set.of()));
    }

    @Test
    @DisplayName("Should send a raw mutation once after a 502 when a comment before it ends with a carriage return")
    void doesNotReplayAMutationBehindACommentWithAnyLineEnding() throws InterruptedException {
        GraphQlInvoker keyed = invokerOfASchemaWithKeys();
        int sent = 0;
        for (String eol : new String[] {"\r", "\n", "\r\n"}) {
            String document = "# a comment" + eol + "mutation { productCreate(product: {title: \"Socks\"}) { product { id } } }";
            for (GraphQlInvoker each : new GraphQlInvoker[] {keyed}) {
                server.enqueue(new MockResponse().setResponseCode(502).setBody("Bad Gateway"));
                // What a resend would get: the mutation would then report success
                server.enqueue(json("{\"data\":{\"productCreate\":{\"product\":{\"id\":\"gid://shopify/Product/2\"}}}}"));

                StepVerifier.create(each.invoke(GraphQlCall.raw(STORE, document, null)))
                    .expectErrorSatisfies(error -> assertThat(((CommerceException) error).httpStatus()).isEqualTo(502))
                    .verify(TIMEOUT);

                assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull();
                assertThat(server.takeRequest(1500, TimeUnit.MILLISECONDS)).as("a second request").isNull();
                assertThat(server.getRequestCount()).isEqualTo(++sent);
                // Use up the answer that was not asked for
                StepVerifier.create(invoker.invoke(GraphQlCall.raw(STORE, "{ shop { name } }", null))).expectNextCount(1).verifyComplete();
                assertThat(server.takeRequest(1, TimeUnit.SECONDS)).isNotNull();
                sent++;
            }
        }
    }

    @Test
    @DisplayName("Should send a raw mutation again after a 502 only when the schema names its root field for the key it carries")
    void replaysARawMutationWithAKeyTheSchemaSupports() {
        String adjust = "mutation($k: String!) { inventoryAdjustQuantities(input: {}) @idempotent(key: $k) { userErrors { message } } }";
        String ok = "{\"data\":{\"inventoryAdjustQuantities\":{\"userErrors\":[]}}}";

        server.enqueue(new MockResponse().setResponseCode(502));
        server.enqueue(json(ok));
        StepVerifier.create(invokerOfASchemaWithKeys().invoke(GraphQlCall.raw(STORE, adjust, Map.of("k", "key-1"))))
            .expectNextCount(1).expectComplete().verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(2);

        // The invoker of a platform without keys sends the same document once
        server.enqueue(new MockResponse().setResponseCode(502));
        StepVerifier.create(invoker.invoke(GraphQlCall.raw(STORE, adjust, Map.of("k", "key-1"))))
            .expectError(CommerceException.class).verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(3);

        // And the directive on a mutation the schema does not name for it is no key
        server.enqueue(new MockResponse().setResponseCode(502));
        StepVerifier.create(invokerOfASchemaWithKeys().invoke(GraphQlCall.raw(STORE,
                "mutation($k: String!) { productCreate(product: {}) @idempotent(key: $k) { product { id } } }", Map.of("k", "key-1"))))
            .expectError(CommerceException.class).verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("Should judge the variables that are sent, not the map they were written from")
    void judgesTheVariablesThatAreSent() throws Exception {
        // A map that another thread changes after the body was written: what is written has no key,
        // what is read afterwards has one
        Map<String, Object> variables = new HashMap<>() {
            @Override
            public Object get(Object key) {
                return "k".equals(key) ? "key-1" : super.get(key);
            }
        };
        variables.put("k", null);
        server.enqueue(new MockResponse().setResponseCode(502));
        server.enqueue(json("{\"data\":{\"inventoryAdjustQuantities\":{\"userErrors\":[]}}}"));

        StepVerifier.create(invokerOfASchemaWithKeys().invoke(GraphQlCall.raw(STORE,
                "mutation($k: String) { inventoryAdjustQuantities(input: {}) @idempotent(key: $k) { userErrors { message } } }", variables)))
            .expectErrorSatisfies(error -> assertThat(((CommerceException) error).httpStatus()).isEqualTo(502))
            .verify(TIMEOUT);

        assertThat(mapper.readTree(server.takeRequest(1, TimeUnit.SECONDS).getBody().readUtf8()).path("variables").path("k").isNull()).isTrue();
        assertThat(server.takeRequest(1500, TimeUnit.MILLISECONDS)).isNull();
        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should report a response that is not a JSON object")
    void reportsUnreadableResponse() {
        server.enqueue(new MockResponse().setBody("upstream timeout"));

        StepVerifier.create(invoker.invoke(GraphQlCall.raw(STORE, "{ shop { name } }", null)))
            .expectErrorSatisfies(error -> assertThat(((CommerceException) error).rawBody()).isEqualTo("upstream timeout"))
            .verify(TIMEOUT);

        assertThat(server.getRequestCount()).isEqualTo(1);
    }
}
