package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.AccessTokenProvider;
import io.github.astroryan.commerce.auth.InMemoryTokenStore;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenRefresher;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.observe.CallEvent;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.observe.RetryEvent;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The call pipeline over HTTP against a local mock server: credentials, the token refresh after
 * a 401, the throttle of each store, and what listeners are told.
 */
class ApiCallExecutorTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.CAFE24, "acmemall");
    private static final StoreRef OTHER_STORE = StoreRef.of(Platform.CAFE24, "othermall");

    private MockWebServer server;
    private ReactorNettyHttpTransport transport;
    private InMemoryTokenStore tokenStore;
    private final AtomicInteger refreshes = new AtomicInteger();

    // Every refresh gives the next token pair: access-2 and refresh-2, access-3 and refresh-3, ...
    private final TokenRefresher refresher = new TokenRefresher() {
        @Override
        public Duration refreshAhead() {
            return Duration.ofMinutes(1);
        }

        @Override
        public Mono<StoreToken> refresh(StoreRef store, StoreToken current) {
            int number = refreshes.incrementAndGet() + 1;
            return Mono.just(token(number));
        }
    };

    private static StoreToken token(int number) {
        return new StoreToken("access-" + number, Instant.now().plus(Duration.ofHours(2)),
            "refresh-" + number, null, Set.of());
    }

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.start();
        transport = new ReactorNettyHttpTransport();
        tokenStore = new InMemoryTokenStore();
        tokenStore.save(STORE, token(1)).block();
    }

    @AfterEach
    void tearDown() throws IOException {
        transport.close();
        server.shutdown();
    }

    private ApiCallExecutor.Builder executor() {
        return ApiCallExecutor.builder()
            .transport(transport)
            .authorizer((call, token) -> call.withHeader("Authorization", "Bearer " + token.accessToken()))
            .tokens(new AccessTokenProvider(tokenStore, refresher, List.of()));
    }

    private HttpCall call(String method, String path, String body) {
        // The IP address: resolving the host name of the mock server can take seconds
        URI uri = URI.create("http://127.0.0.1:" + server.getPort() + path);
        return new HttpCall(method, uri, Map.of("Content-Type", List.of("application/json")),
            body != null ? body.getBytes(java.nio.charset.StandardCharsets.UTF_8) : null);
    }

    private RecordedRequest takeRequest() throws InterruptedException {
        return server.takeRequest(1, TimeUnit.SECONDS);
    }

    @Test
    @DisplayName("Should send the store's token with the headers of the authorizer")
    void sendsTokenOfStore() throws Exception {
        server.enqueue(new MockResponse().setBody("{\"ok\":true}"));

        StepVerifier.create(executor().build().execute(STORE, "products", call("GET", "/products", null), ReplaySafety.SAFE))
            .assertNext(result -> {
                assertThat(result.status()).isEqualTo(200);
                assertThat(result.bodyText()).isEqualTo("{\"ok\":true}");
            })
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(takeRequest().getHeader("Authorization")).isEqualTo("Bearer access-1");
        assertThat(refreshes).hasValue(0);
    }

    @Test
    @DisplayName("401: the token is refreshed once and the request is sent exactly once more, also a write")
    void refreshesTokenAfterUnauthorizedAndSendsOnceMore() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(401).setBody("{\"error\":\"invalid_token\"}"));
        server.enqueue(new MockResponse().setBody("{\"order\":{\"id\":1}}"));

        StepVerifier.create(executor().build()
                .execute(STORE, "orderCreate", call("POST", "/orders", "{\"title\":\"A\"}"), ReplaySafety.UNSAFE))
            .assertNext(result -> assertThat(result.bodyText()).contains("\"id\":1"))
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(refreshes).hasValue(1);
        assertThat(server.getRequestCount()).isEqualTo(2);
        RecordedRequest first = takeRequest();
        RecordedRequest second = takeRequest();
        assertThat(first.getHeader("Authorization")).isEqualTo("Bearer access-1");
        assertThat(second.getHeader("Authorization")).isEqualTo("Bearer access-2");
        // The resend is the same request
        assertThat(second.getMethod()).isEqualTo("POST");
        assertThat(second.getBody().readUtf8()).isEqualTo(first.getBody().readUtf8()).isEqualTo("{\"title\":\"A\"}");
        // The new pair is stored
        assertThat(tokenStore.load(STORE).block().refreshToken()).isEqualTo("refresh-2");
    }

    @Test
    @DisplayName("401 after the refresh: the failure reaches the caller, without a second refresh or a third send")
    void doesNotLoopOnUnauthorized() {
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setResponseCode(401));
        server.enqueue(new MockResponse().setBody("{}"));

        StepVerifier.create(executor().build().execute(STORE, "products", call("GET", "/products", null), ReplaySafety.SAFE))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(CommerceException.class);
                assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.AUTHENTICATION);
                assertThat(((CommerceException) error).httpStatus()).isEqualTo(401);
                assertThat(((CommerceException) error).store()).isEqualTo(STORE);
            })
            .verify(TIMEOUT);

        assertThat(refreshes).hasValue(1);
        assertThat(server.getRequestCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("401 and a refresh the platform rejects: reauthorization is required and nothing is sent again")
    void failsWhenRefreshIsRejected() {
        server.enqueue(new MockResponse().setResponseCode(401));
        TokenRefresher rejecting = new TokenRefresher() {
            @Override
            public Duration refreshAhead() {
                return Duration.ofMinutes(1);
            }

            @Override
            public Mono<StoreToken> refresh(StoreRef store, StoreToken current) {
                return Mono.error(CommerceException.builder(ErrorKind.REAUTHORIZATION_REQUIRED, "invalid_grant").store(store).build());
            }
        };
        ApiCallExecutor executor = executor().tokens(new AccessTokenProvider(tokenStore, rejecting, List.of())).build();

        StepVerifier.create(executor.execute(STORE, "products", call("GET", "/products", null), ReplaySafety.SAFE))
            .expectError(ReauthorizationRequiredException.class)
            .verify(TIMEOUT);

        assertThat(server.getRequestCount()).isEqualTo(1);
        // The old pair is still stored
        assertThat(tokenStore.load(STORE).block().refreshToken()).isEqualTo("refresh-1");
    }

    @Test
    @DisplayName("Without a token provider a 401 goes to the caller after one send")
    void unauthorizedWithoutTokenProvider() {
        server.enqueue(new MockResponse().setResponseCode(401));
        ApiCallExecutor executor = ApiCallExecutor.builder()
            .transport(transport)
            .authorizer((call, token) -> {
                assertThat(token).isNull();
                return call.withHeader("X-Api-Key", "fixed");
            })
            .build();

        StepVerifier.create(executor.execute(STORE, "products", call("GET", "/products", null), ReplaySafety.SAFE))
            .expectErrorSatisfies(error -> assertThat(((CommerceException) error).httpStatus()).isEqualTo(401))
            .verify(TIMEOUT);

        assertThat(server.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Each store has its own throttle: an exhausted store does not delay another")
    void throttleIsPerStore() {
        tokenStore.save(OTHER_STORE, token(1)).block();
        List<StoreRef> throttled = new ArrayList<>();
        // A throttle with one permit that is never restored
        ApiCallExecutor executor = executor()
            .throttle(store -> {
                throttled.add(store);
                AtomicBoolean used = new AtomicBoolean();
                return call -> used.compareAndSet(false, true) ? Mono.empty() : Mono.error(CommerceException
                    .builder(ErrorKind.RATE_LIMITED, "No permit left for " + store.storeId()).build());
            })
            .build();
        server.enqueue(new MockResponse().setBody("{}"));
        server.enqueue(new MockResponse().setBody("{}"));
        server.enqueue(new MockResponse().setBody("{}"));

        // The first call of the store takes its only permit
        executor.execute(STORE, "products", call("GET", "/a", null), ReplaySafety.SAFE).block(TIMEOUT);
        // The second call of the same store cannot get a permit in time, and nothing is sent
        StepVerifier.create(executor.execute(STORE, "products", call("GET", "/a", null), ReplaySafety.SAFE))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(RateLimitedException.class).hasMessageContaining("acmemall");
                assertThat(((CommerceException) error).httpStatus()).isZero();
            })
            .verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(1);

        // The other store is served at once from its own bucket
        StepVerifier.create(executor.execute(OTHER_STORE, "products", call("GET", "/b", null), ReplaySafety.SAFE))
            .expectNextCount(1)
            .expectComplete()
            .verify(TIMEOUT);
        assertThat(server.getRequestCount()).isEqualTo(2);
        // One throttle was made per store, once
        assertThat(throttled).containsExactly(STORE, OTHER_STORE);
    }

    @Test
    @DisplayName("The throttle sees every response, so a platform can correct it from headers")
    void throttleIsUpdatedFromResponse() {
        server.enqueue(new MockResponse().setBody("{}").addHeader("X-Api-Call-Limit", "39/40"));
        List<String> seen = new ArrayList<>();
        Throttle throttle = new Throttle() {
            @Override
            public Mono<Void> acquire(HttpCall call) {
                return Mono.empty();
            }

            @Override
            public void update(HttpResult result) {
                seen.add(result.header("x-api-call-limit"));
            }
        };

        executor().throttle(store -> throttle).build()
            .execute(STORE, "products", call("GET", "/products", null), ReplaySafety.SAFE).block(TIMEOUT);

        assertThat(seen).containsExactly("39/40");
    }

    @Test
    @DisplayName("A connection failure is reported as TRANSPORT and is not sent again, also for a read")
    void connectionFailureIsNotRetried() throws IOException {
        HttpCall call = call("GET", "/products", null);
        server.shutdown();
        List<RetryEvent> retries = new ArrayList<>();
        ApiCallExecutor executor = executor().listeners(List.of(new CommerceListener() {
            @Override
            public void onRetry(RetryEvent event) {
                retries.add(event);
            }
        })).build();

        StepVerifier.create(executor.execute(STORE, "products", call, ReplaySafety.SAFE))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(CommerceException.class);
                assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.TRANSPORT);
                assertThat(((CommerceException) error).httpStatus()).isZero();
                assertThat(error.getCause()).isNotNull();
            })
            .verify(TIMEOUT);

        assertThat(retries).isEmpty();
    }

    @Test
    @DisplayName("Listeners hear of every send and of every resend, and a failing listener changes nothing")
    void listenersAreTold() {
        server.enqueue(new MockResponse().setResponseCode(429).addHeader("Retry-After", "0.05").addHeader("X-Trace-ID", "t-1"));
        server.enqueue(new MockResponse().setBody("{}").addHeader("X-Trace-ID", "t-2"));
        List<CallEvent> calls = new ArrayList<>();
        List<RetryEvent> retries = new ArrayList<>();
        CommerceListener failing = new CommerceListener() {
            @Override
            public void onCall(CallEvent event) {
                throw new IllegalStateException("listener bug");
            }
        };
        CommerceListener recording = new CommerceListener() {
            @Override
            public void onCall(CallEvent event) {
                calls.add(event);
            }

            @Override
            public void onRetry(RetryEvent event) {
                retries.add(event);
            }
        };

        executor().listeners(List.of(failing, recording)).build()
            .execute(STORE, "orderCreate", call("POST", "/orders", "{}"), ReplaySafety.UNSAFE).block(TIMEOUT);

        assertThat(calls).extracting(CallEvent::status).containsExactly(429, 200);
        assertThat(calls).extracting(CallEvent::attempt).containsExactly(1, 2);
        assertThat(calls).extracting(CallEvent::store).containsOnly(STORE);
        assertThat(calls).extracting(CallEvent::operation).containsOnly("orderCreate");
        assertThat(calls.get(1).responseHeaders().get("x-trace-id")).containsExactly("t-2");
        assertThat(retries).hasSize(1);
        assertThat(retries.get(0).reason()).isEqualTo(ErrorKind.RATE_LIMITED);
        assertThat(retries.get(0).delay()).isEqualTo(Duration.ofMillis(50));
        assertThat(retries.get(0).retry()).isEqualTo(1);
    }
}
