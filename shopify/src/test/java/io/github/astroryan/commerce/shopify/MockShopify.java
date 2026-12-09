package io.github.astroryan.commerce.shopify;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.concurrent.TimeUnit;

/** A mock server in the place of Shopify, with the entry class pointed at it. For the tests of the new runtime. */
public final class MockShopify implements AutoCloseable {

    public static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "snowdevil.myshopify.com");
    public static final String CLIENT_SECRET = "test-client-secret";

    public final MockWebServer server = new MockWebServer();
    public final CommerceRuntime runtime = CommerceRuntime.builder().build();
    public final Shopify shopify;

    public MockShopify() {
        this(false);
    }

    public MockShopify(boolean clientCredentials) {
        this(clientCredentials, Clock.systemUTC());
    }

    /** @param clock the moment the token grants count a token's lifetime from */
    public MockShopify(boolean clientCredentials, Clock clock) {
        try {
            server.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ShopifyApp app = ShopifyApp.builder().clientId("test-client-id").clientSecret(CLIENT_SECRET)
            .scopes("read_products", "write_products").redirectUri(URI.create("https://app.example/callback"))
            .clientCredentials(clientCredentials).build();
        // the address, not "localhost": resolving the name costs seconds per connection on some machines
        shopify = Shopify.create(app, runtime, "http://127.0.0.1:" + server.getPort(), clock);
    }

    /** Stores a token that does not expire. */
    public MockShopify withToken(String accessToken) {
        return withToken(StoreToken.nonExpiring(accessToken));
    }

    public MockShopify withToken(StoreToken token) {
        runtime.tokenStore().save(STORE, token).block();
        return this;
    }

    public StoreToken storedToken() {
        return runtime.tokenStore().load(STORE).block();
    }

    public void enqueueJson(String body) {
        enqueue(200, body);
    }

    public void enqueue(int status, String body) {
        server.enqueue(new MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json").setBody(body));
    }

    /** A file under {@code src/test/resources/fixtures}. */
    public void enqueueFixture(String path) {
        enqueueJson(fixture(path));
    }

    public RecordedRequest takeRequest() {
        try {
            RecordedRequest request = server.takeRequest(5, TimeUnit.SECONDS);
            if (request == null) {
                throw new AssertionError("No request arrived");
            }
            return request;
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }

    /**
     * The recorded requests that no test has taken yet, each with its number on its connection, for the message of
     * a failed assertion on how many requests arrived: it shows what the unexpected one was and whether it came on
     * the connection of the others.
     */
    public String describeRecordedRequests() {
        StringBuilder all = new StringBuilder();
        try {
            for (RecordedRequest request = server.takeRequest(0, TimeUnit.MILLISECONDS); request != null;
                 request = server.takeRequest(0, TimeUnit.MILLISECONDS)) {
                all.append(System.lineSeparator()).append(request.getRequestLine()).append(" (request ")
                    .append(request.getSequenceNumber()).append(" of its connection, ").append(request.getHeader("User-Agent"))
                    // the mock server also counts a request it could not read to its end
                    .append(request.getFailure() == null ? "" : ", read failed: " + request.getFailure())
                    .append(") ").append(request.getBody().readUtf8());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        return all.toString();
    }

    /** The JSON body of the next recorded request. */
    public JsonNode takeJson() {
        try {
            return runtime.mapper().readTree(takeRequest().getBody().readUtf8());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String fixture(String path) {
        try (InputStream in = MockShopify.class.getResourceAsStream("/fixtures/" + path)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public void close() {
        try {
            server.shutdown();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } finally {
            runtime.close();
        }
    }
}
