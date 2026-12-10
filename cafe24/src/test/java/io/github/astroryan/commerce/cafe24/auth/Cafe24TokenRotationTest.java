package io.github.astroryan.commerce.cafe24.auth;

import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.cafe24.Cafe24TestSupport;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.api.StoreStoreApi.GetStoreRequest;
import io.github.astroryan.commerce.cafe24.admin.v2026_09_01.model.GetStoreResponse;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.testing.LocalServers;
import okhttp3.mockwebserver.Dispatcher;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Cafe24 rotates the refresh token on every refresh and revokes the old one at once. These tests
 * run the real pipeline (entry class, token provider, in-memory token store, HTTP) against a mock
 * mall and show that a pair is never used before it is stored, never lost by a failed refresh,
 * and never refreshed twice.
 */
class Cafe24TokenRotationTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef MALL = StoreRef.of(Platform.CAFE24, "acmemall");

    // The token endpoint counts lifetimes on this clock, which stands still at the start of the test
    private final Clock clock = Clock.fixed(Instant.now(), ZoneOffset.UTC);

    private final List<String> tokenRequests = new CopyOnWriteArrayList<>();
    private final List<String> dataRequests = new CopyOnWriteArrayList<>();
    // The refresh token the store held at the moment each data request arrived
    private final List<String> storedWhenUsed = new CopyOnWriteArrayList<>();
    private MockWebServer server;
    private CommerceRuntime runtime;
    private Cafe24 cafe24;
    private volatile Function<RecordedRequest, MockResponse> tokenEndpoint = request -> json(200, pair("new"));
    private volatile Function<RecordedRequest, MockResponse> adminApi = request -> json(200, "{\"store\":{\"mall_id\":\"acmemall\"}}");

    @BeforeEach
    void setUp() throws IOException {
        server = LocalServers.mockWebServer();
        server.setDispatcher(new Dispatcher() {
            @Override
            public MockResponse dispatch(RecordedRequest request) {
                if (request.getPath().equals("/api/v2/oauth/token")) {
                    tokenRequests.add(request.getHeader("Authorization") + " " + request.getBody().readUtf8());
                    return tokenEndpoint.apply(request);
                }
                StoreToken stored = runtime.tokenStore().load(MALL).block();
                storedWhenUsed.add(stored.refreshToken());
                dataRequests.add(request.getMethod() + " " + request.getPath() + " " + request.getHeader("Authorization"));
                return adminApi.apply(request);
            }
        });
        server.start();
        runtime = CommerceRuntime.builder().build();
        cafe24 = Cafe24TestSupport.create(Cafe24App.builder().clientId("app-id").clientSecret("app-secret").build(), runtime,
            "http://127.0.0.1:" + server.getPort(), clock);
    }

    @AfterEach
    void tearDown() throws IOException {
        runtime.close();
        server.shutdown();
    }

    private static MockResponse json(int status, String body) {
        return new MockResponse().setResponseCode(status).setBody(body).addHeader("Content-Type", "application/json");
    }

    /** A token response as the OAuth guide shows it: timestamps without offset, two hours and two weeks. */
    private static String pair(String name) {
        return """
            {"access_token":"access-%s","expires_at":"2026-12-09T14:00:00.000","refresh_token":"refresh-%s",
             "refresh_token_expires_at":"2026-12-23T12:00:00.000","client_id":"app-id","mall_id":"acmemall",
             "user_id":"admin","scopes":["mall.read_store"],"issued_at":"2026-12-09T12:00:00.000","shop_no":"1",
             "token_type":"Bearer"}""".formatted(name, name);
    }

    private void store(String name, Duration validFor) {
        runtime.tokenStore().save(MALL, new StoreToken("access-" + name, Instant.now().plus(validFor),
            "refresh-" + name, Instant.now().plus(Duration.ofDays(14)), Set.of("mall.read_store"))).block();
    }

    private Mono<GetStoreResponse> call() {
        return cafe24.admin(MALL).storeStore().getStore(GetStoreRequest.builder().build());
    }

    @Test
    void theNewRefreshTokenIsStoredBeforeTheNewAccessTokenIsUsed() {
        store("old", Duration.ofMinutes(1));

        assertThat(call().block(TIMEOUT).getStore()).isNotNull();

        String basic = "Basic " + Base64.getEncoder().encodeToString("app-id:app-secret".getBytes());
        assertThat(tokenRequests).containsExactly(basic + " grant_type=refresh_token&refresh_token=refresh-old");
        assertThat(dataRequests).containsExactly("GET /api/v2/admin/store Bearer access-new");
        assertThat(storedWhenUsed).containsExactly("refresh-new");

        StoreToken stored = runtime.tokenStore().load(MALL).block();
        assertThat(stored.accessToken()).isEqualTo("access-new");
        // Lifetimes are the differences to issued_at, counted from the moment the response is read on the
        // clock given to Cafe24: the zone of the fields does not matter
        assertThat(stored.accessExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofHours(2)));
        assertThat(stored.refreshExpiresAt()).isEqualTo(clock.instant().plus(Duration.ofDays(14)));
        assertThat(stored.scopes()).containsExactly("mall.read_store");
    }

    @Test
    void aTokenThatIsStillValidIsNotRefreshed() {
        store("old", Duration.ofMinutes(30));

        call().block(TIMEOUT);

        assertThat(tokenRequests).isEmpty();
        assertThat(dataRequests).containsExactly("GET /api/v2/admin/store Bearer access-old");
    }

    @Test
    void aRefreshThatFailsWithoutAnAnswerAboutTheGrantLeavesTheOldPair() {
        store("old", Duration.ofMinutes(1));
        StoreToken before = runtime.tokenStore().load(MALL).block();
        tokenEndpoint = request -> json(503, "{\"error\":\"temporarily_unavailable\"}");

        assertThatThrownBy(() -> call().block(TIMEOUT))
            .isInstanceOfSatisfying(CommerceException.class, failure -> {
                assertThat(failure.kind()).isEqualTo(ErrorKind.SERVER);
                assertThat(failure.httpStatus()).isEqualTo(503);
            });

        assertThat(runtime.tokenStore().load(MALL).block()).isEqualTo(before);
        assertThat(tokenRequests).hasSize(1);
        assertThat(dataRequests).isEmpty();
    }

    @Test
    void aRefreshThatCafe24RejectsLeavesTheOldPairAndAsksForReauthorization() {
        store("old", Duration.ofMinutes(1));
        StoreToken before = runtime.tokenStore().load(MALL).block();
        tokenEndpoint = request -> json(400, "{\"error\":\"invalid_grant\",\"error_description\":\"Invalid refresh_token\"}");

        assertThatThrownBy(() -> call().block(TIMEOUT))
            .isInstanceOfSatisfying(ReauthorizationRequiredException.class, failure -> {
                assertThat(failure.store()).isEqualTo(MALL);
                assertThat(failure.platformCode()).isEqualTo("invalid_grant");
                assertThat(failure.httpStatus()).isEqualTo(400);
            });

        assertThat(runtime.tokenStore().load(MALL).block()).isEqualTo(before);
        assertThat(dataRequests).isEmpty();
    }

    @Test
    void twoConcurrentCallersCauseOneRefresh() {
        store("old", Duration.ofMinutes(1));
        // Slow enough for the second caller to arrive while the refresh runs
        tokenEndpoint = request -> json(200, pair("new")).setBodyDelay(300, TimeUnit.MILLISECONDS);

        Mono.zip(call(), call(), call()).block(TIMEOUT);

        assertThat(tokenRequests).hasSize(1);
        assertThat(dataRequests).hasSize(3).allMatch(request -> request.endsWith("Bearer access-new"));
        assertThat(storedWhenUsed).containsOnly("refresh-new");
    }

    @Test
    void aRejectedAccessTokenIsRefreshedOnceAndTheCallIsSentAgain() {
        store("old", Duration.ofMinutes(30));
        adminApi = request -> request.getHeader("Authorization").equals("Bearer access-old")
            ? json(401, "{\"error\":{\"code\":401,\"message\":\"Authority to access is not valid.\"}}")
            : json(200, "{\"store\":{\"mall_id\":\"acmemall\"}}");

        assertThat(call().block(TIMEOUT).getStore().getMallId()).isEqualTo("acmemall");

        assertThat(tokenRequests).hasSize(1);
        assertThat(dataRequests).containsExactly("GET /api/v2/admin/store Bearer access-old",
            "GET /api/v2/admin/store Bearer access-new");
    }

    @Test
    void aTokenWithoutRefreshTokenCannotBeRefreshed() {
        runtime.tokenStore().save(MALL, new StoreToken("access-only", Instant.now().plusSeconds(10), null, null, Set.of())).block();

        assertThatThrownBy(() -> call().block(TIMEOUT)).isInstanceOf(ReauthorizationRequiredException.class);
        assertThat(tokenRequests).isEmpty();
    }
}
