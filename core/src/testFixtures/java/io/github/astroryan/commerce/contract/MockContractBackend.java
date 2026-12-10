package io.github.astroryan.commerce.contract;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.HttpUrl;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The mock-server backend of the contract kit, shared by all platform modules: it plays the
 * fixture files of a scenario over a {@link MockWebServer} and compares what the adapter sent
 * with what the scenario expects. A platform module supplies the fixtures and a subclass that
 * builds its adapter on the server's URL; it writes no player of its own.
 *
 * <p><b>Fixtures.</b> {@code src/test/resources/contract/<scenario>/} holds numbered pairs
 * {@code 01-request.json}, {@code 01-response.json}, {@code 02-…}, and a {@code source.txt} that
 * says where each response comes from. The Nth request the adapter sends is answered with the
 * Nth response, whatever it is; {@link #verifyRecordedRequests} then compares. A scenario that
 * sends nothing has no directory. A pair {@code 00-request.json}, {@code 00-response.json} comes
 * before the pair 01 when it exists: it is for the read of the store that an adapter makes once
 * before its first write (the store's currency), so that the scenario's own pairs keep their numbers.
 *
 * <pre>
 * 01-request.json   {"method": "GET", "path": "/api/v2/admin/products",
 *                    "query": {"limit": "2", "embed": ["variants", "options"]},
 *                    "headers": {"X-Cafe24-Api-Version": "2026-09-01"},
 *                    "body": {…}}
 * 01-response.json  {"status": 200, "headers": {"Link": "&lt;{{baseUrl}}/next&gt;; rel=\"next\""}, "body": {…}}
 * </pre>
 *
 * <p>How a request is compared:
 * <ul>
 *   <li>{@code method} and {@code path} must be equal. The path is the encoded path of the request,
 *       without the query.</li>
 *   <li>{@code query} is the whole query: every name with its value, or with an array for a
 *       repeated name. Without the key the request must have no query.</li>
 *   <li>{@code headers}: only the headers named here are compared; names in any case.</li>
 *   <li>{@code body} must equal the JSON body that was sent. A GraphQL adapter writes
 *       {@code variables} instead, which is compared with the {@code variables} of the sent body.
 *       Without either key the request must have no body.</li>
 * </ul>
 * A response has {@code status} (200 without the key), {@code headers} and {@code body}: JSON, sent
 * with {@code Content-Type: application/json}; a JSON string is sent as that text; no body without
 * the key. {@code {{baseUrl}}} in a header value or in the body becomes the server's URL.
 *
 * <p>A request beyond the last pair is answered with HTTP 400 and fails the comparison.
 */
public abstract class MockContractBackend implements ContractBackend, AutoCloseable {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String BASE_URL = "{{baseUrl}}";

    private final List<RecordedRequest> requests = Collections.synchronizedList(new ArrayList<>());
    private final List<Class<?>> ignored = Collections.synchronizedList(new ArrayList<>());
    // Starts at the real time, so that tokens and dates of the fixtures are judged as before
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.now());
    private final Clock clock = new Clock() {
        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now.get();
        }
    };
    private MockWebServer server;
    private String scenario;
    private List<JsonNode> expected = List.of();

    /**
     * Builds the adapter under test for one store of the platform.
     *
     * @param baseUrl  the URL of the mock server, without a trailing slash; every host of the
     *                 platform (API, authorization) is a path under it
     * @param listener must be among the listeners of the adapter's runtime: it collects the
     *                 extensions the adapter reports as ignored
     */
    protected abstract CommerceClient createClient(String baseUrl, CommerceListener listener);

    @Override
    public final CommerceClient client(String scenario) {
        close();
        this.scenario = scenario;
        this.expected = load(scenario, "request");
        List<JsonNode> responses = load(scenario, "response");
        if (expected.size() != responses.size()) {
            throw new IllegalStateException("contract/" + scenario + " has " + expected.size() + " request and "
                    + responses.size() + " response files; they come in pairs");
        }
        if (!expected.isEmpty() && resource(scenario, "source.txt") == null) {
            throw new IllegalStateException("contract/" + scenario + "/source.txt is missing: it says where each "
                    + "response comes from (docs <URL> <date>, or live <date>)");
        }
        requests.clear();
        ignored.clear();
        server = LocalServers.mockWebServer();
        String name = scenario;
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                int index;
                synchronized (requests) {
                    index = requests.size();
                    requests.add(request);
                }
                return index < responses.size()
                        ? response(responses.get(index))
                        : new MockResponse().setResponseCode(400).setBody("MockContractBackend: scenario " + name
                                + " has " + responses.size() + " fixture pairs and this is request " + (index + 1));
            }
        });
        try {
            server.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return createClient(baseUrl(), new CommerceListener() {
            @Override
            public void onExtensionIgnored(Platform target, Class<?> extensionType) {
                ignored.add(extensionType);
            }
        });
    }

    /**
     * The clock of the scenario, which {@link #advanceClock} moves and nothing else does. A subclass
     * gives it to its runtime: {@code CommerceRuntime.builder().clock(clock())}.
     */
    protected final Clock clock() {
        return clock;
    }

    @Override
    public final void advanceClock(Duration time) {
        now.updateAndGet(instant -> instant.plus(time));
    }

    @Override
    public final int requestCount() {
        return requests.size();
    }

    @Override
    public final List<Class<?>> ignoredExtensions() {
        return List.copyOf(ignored);
    }

    @Override
    public final void verifyRecordedRequests(String scenario) {
        assertThat(scenario).as("the scenario that was started with client(...)").isEqualTo(this.scenario);
        List<RecordedRequest> sent = List.copyOf(requests);
        assertThat(sent.stream().map(request -> request.getMethod() + " " + request.getPath()))
                .as("the requests of scenario %s, of which contract/%s/ expects %d", scenario, scenario, expected.size())
                .hasSize(expected.size());
        int first = firstNumber(scenario);
        for (int i = 0; i < expected.size(); i++) {
            compare(String.format("contract/%s/%02d-request.json", scenario, i + first), expected.get(i), sent.get(i));
        }
    }

    /** Stops the mock server. The contract classes call it after every scenario. */
    @Override
    public void close() {
        if (server != null) {
            try {
                server.shutdown();
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
            server = null;
        }
    }

    private String baseUrl() {
        // The IP address: resolving the host name of the mock server can take seconds
        return "http://127.0.0.1:" + server.getPort();
    }

    private MockResponse response(JsonNode fixture) {
        MockResponse response = new MockResponse().setResponseCode(fixture.path("status").asInt(200));
        JsonNode body = fixture.get("body");
        if (body != null && !body.isNull()) {
            response.setBody((body.isTextual() ? body.asText() : body.toString()).replace(BASE_URL, baseUrl()));
            if (!body.isTextual()) {
                response.setHeader("Content-Type", "application/json");
            }
        }
        fixture.path("headers").properties().forEach(header ->
                response.setHeader(header.getKey(), header.getValue().asText().replace(BASE_URL, baseUrl())));
        return response;
    }

    private static void compare(String file, JsonNode expected, RecordedRequest sent) {
        HttpUrl url = sent.getRequestUrl();
        assertThat(sent.getMethod()).as("%s: method", file).isEqualTo(expected.path("method").asText());
        assertThat(url.encodedPath()).as("%s: path", file).isEqualTo(expected.path("path").asText());

        Map<String, List<String>> query = new LinkedHashMap<>();
        expected.path("query").properties().forEach(parameter -> {
            List<String> values = new ArrayList<>();
            if (parameter.getValue().isArray()) {
                parameter.getValue().forEach(value -> values.add(value.asText()));
            } else {
                values.add(parameter.getValue().asText());
            }
            query.put(parameter.getKey(), values);
        });
        Map<String, List<String>> sentQuery = new LinkedHashMap<>();
        url.queryParameterNames().forEach(name -> sentQuery.put(name, url.queryParameterValues(name)));
        assertThat(sentQuery).as("%s: query", file).isEqualTo(query);

        expected.path("headers").properties().forEach(header ->
                assertThat(sent.getHeader(header.getKey())).as("%s: header %s", file, header.getKey())
                        .isEqualTo(header.getValue().asText()));

        String body = sent.getBody().clone().readUtf8();
        if (expected.has("body")) {
            assertThat(tree(file, body)).as("%s: body", file).isEqualTo(expected.get("body"));
        } else if (expected.has("variables")) {
            assertThat(tree(file, body).path("variables")).as("%s: GraphQL variables", file)
                    .isEqualTo(expected.get("variables"));
        } else {
            assertThat(body).as("%s: body", file).isEmpty();
        }
    }

    private static JsonNode tree(String file, String body) {
        try {
            return JSON.readTree(body);
        } catch (IOException e) {
            throw new AssertionError(file + ": the request body is not JSON: " + body, e);
        }
    }

    /** 0 when the scenario has the pair 00, else 1. */
    private static int firstNumber(String scenario) {
        return resource(scenario, "00-request.json") != null ? 0 : 1;
    }

    /** The files 01-<kind>.json, 02-<kind>.json, … of a scenario, as far as they exist, after 00-<kind>.json if there is one. */
    private static List<JsonNode> load(String scenario, String kind) {
        List<JsonNode> files = new ArrayList<>();
        for (int number = firstNumber(scenario); ; number++) {
            String file = String.format("%02d-%s.json", number, kind);
            byte[] content = resource(scenario, file);
            if (content == null) {
                return files;
            }
            try {
                files.add(JSON.readTree(content));
            } catch (IOException e) {
                throw new IllegalStateException("contract/" + scenario + "/" + file + " is not JSON", e);
            }
        }
    }

    private static byte[] resource(String scenario, String file) {
        try (InputStream in = Thread.currentThread().getContextClassLoader()
                .getResourceAsStream("contract/" + scenario + "/" + file)) {
            return in == null ? null : in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
