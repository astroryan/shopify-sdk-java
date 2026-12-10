package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.ReauthorizationRequiredException;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.observe.TokenEvent;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * When a token is refreshed, and that a store's token is never refreshed twice at the same time.
 */
class AccessTokenProviderTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.CAFE24, "acmemall");
    private static final Instant NOW = Instant.parse("2026-12-09T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    private final InMemoryTokenStore store = new InMemoryTokenStore();
    private final AtomicInteger refreshes = new AtomicInteger();
    private final List<StoreToken> refreshedFrom = new ArrayList<>();
    private final List<TokenEvent> events = new ArrayList<>();
    private final CommerceListener listener = new CommerceListener() {
        @Override
        public void onTokenRefresh(TokenEvent event) {
            events.add(event);
        }
    };

    private static StoreToken token(String name, Duration validFor) {
        return new StoreToken("access-" + name, validFor != null ? NOW.plus(validFor) : null,
            "refresh-" + name, null, Set.of("mall.read_product"));
    }

    // Refreshes at once: the token "new", valid for two hours
    private TokenRefresher refresher() {
        return refresher(Mono.just(token("new", Duration.ofHours(2))));
    }

    private TokenRefresher refresher(Mono<StoreToken> result) {
        return new TokenRefresher() {
            @Override
            public Duration refreshAhead() {
                return Duration.ofMinutes(5);
            }

            @Override
            public Mono<StoreToken> refresh(StoreRef store, StoreToken current) {
                refreshes.incrementAndGet();
                refreshedFrom.add(current);
                return result;
            }
        };
    }

    private AccessTokenProvider provider(TokenRefresher refresher) {
        return new AccessTokenProvider(store, refresher, List.of(listener), CLOCK);
    }

    @Test
    @DisplayName("A token that does not expire, or expires later than the refresh-ahead time, is used as it is")
    void usesValidToken() {
        store.save(STORE, StoreToken.nonExpiring("permanent")).block();
        assertThat(provider(refresher()).token(STORE).block(TIMEOUT).accessToken()).isEqualTo("permanent");

        store.save(STORE, token("old", Duration.ofMinutes(6))).block();
        assertThat(provider(refresher()).token(STORE).block(TIMEOUT).accessToken()).isEqualTo("access-old");

        assertThat(refreshes).hasValue(0);
        assertThat(events).isEmpty();
    }

    @Test
    @DisplayName("A token that expires within the refresh-ahead time, or has expired, is refreshed and the new one is stored")
    void refreshesExpiringToken() {
        for (Duration validFor : new Duration[] {Duration.ofMinutes(5), Duration.ofMinutes(1), Duration.ofMinutes(-10)}) {
            store.save(STORE, token("old", validFor)).block();

            assertThat(provider(refresher()).token(STORE).block(TIMEOUT).accessToken()).isEqualTo("access-new");
            assertThat(store.load(STORE).block().refreshToken()).isEqualTo("refresh-new");
        }
        assertThat(refreshes).hasValue(3);
        assertThat(refreshedFrom).extracting(StoreToken::refreshToken).containsOnly("refresh-old");
        assertThat(events).extracting(TokenEvent::outcome).containsOnly(TokenEvent.Outcome.REFRESHED);
        assertThat(events).hasSize(3);
    }

    @Test
    @DisplayName("Two concurrent callers that find the same token expiring cause one refresh and get the same new token")
    void twoConcurrentCallersCauseOneRefresh() throws Exception {
        store.save(STORE, token("old", Duration.ofMinutes(1))).block();
        // The refresh does not answer until the test lets it: both callers are waiting by then
        Sinks.One<StoreToken> platform = Sinks.one();
        AccessTokenProvider provider = provider(refresher(platform.asMono()));

        CompletableFuture<StoreToken> first = provider.token(STORE).toFuture();
        CompletableFuture<StoreToken> second = provider.token(STORE).toFuture();
        assertThat(first).isNotDone();
        assertThat(second).isNotDone();
        assertThat(refreshes).hasValue(1);

        platform.tryEmitValue(token("new", Duration.ofHours(2)));

        assertThat(first.get(10, TimeUnit.SECONDS).accessToken()).isEqualTo("access-new");
        assertThat(second.get(10, TimeUnit.SECONDS)).isSameAs(first.get());
        // The old refresh token was used exactly once: a second use would be rejected by a
        // platform that rotates refresh tokens
        assertThat(refreshes).hasValue(1);
        assertThat(events).hasSize(1);

        // A caller that still holds the old token and arrives afterwards gets the stored one
        assertThat(provider.refreshRejected(STORE, token("old", Duration.ofMinutes(1))).block(TIMEOUT).accessToken())
            .isEqualTo("access-new");
        assertThat(refreshes).hasValue(1);
    }

    @Test
    @DisplayName("Many threads asking at once cause one refresh")
    void manyThreadsCauseOneRefresh() throws Exception {
        store.save(STORE, token("old", Duration.ofMinutes(1))).block();
        AccessTokenProvider provider = provider(refresher(
            Mono.delay(Duration.ofMillis(200)).thenReturn(token("new", Duration.ofHours(2)))));

        List<CompletableFuture<StoreToken>> callers = new ArrayList<>();
        for (int i = 0; i < 16; i++) {
            callers.add(CompletableFuture.supplyAsync(() -> provider.token(STORE).block(TIMEOUT)));
        }
        for (CompletableFuture<StoreToken> caller : callers) {
            assertThat(caller.get(10, TimeUnit.SECONDS).accessToken()).isEqualTo("access-new");
        }
        assertThat(refreshes).hasValue(1);
    }

    @Test
    @DisplayName("A refresh the platform rejects fails with ReauthorizationRequiredException, tells the listener and keeps the old token")
    void rejectedRefreshRequiresReauthorization() {
        StoreToken old = token("old", Duration.ofMinutes(1));
        store.save(STORE, old).block();
        CommerceException rejected = CommerceException.builder(ErrorKind.REAUTHORIZATION_REQUIRED, "invalid_grant")
            .store(STORE).httpStatus(400).platformCode("invalid_grant").build();

        StepVerifier.create(provider(refresher(Mono.error(rejected))).token(STORE))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ReauthorizationRequiredException.class).isSameAs(rejected);
                assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.REAUTHORIZATION_REQUIRED);
            })
            .verify(TIMEOUT);

        assertThat(events).extracting(TokenEvent::outcome).containsExactly(TokenEvent.Outcome.REAUTHORIZATION_REQUIRED);
        assertThat(events.get(0).store()).isEqualTo(STORE);
        assertThat(store.load(STORE).block()).isEqualTo(old);
    }

    @Test
    @DisplayName("A refresh that fails for another reason passes the failure on, keeps the token and can be tried again")
    void failedRefreshCanBeRepeated() {
        StoreToken old = token("old", Duration.ofMinutes(1));
        store.save(STORE, old).block();
        CommerceException unavailable = CommerceException.builder(ErrorKind.SERVER, "HTTP 503").httpStatus(503).build();

        StepVerifier.create(provider(refresher(Mono.error(unavailable))).token(STORE))
            .expectErrorSatisfies(error -> assertThat(error).isSameAs(unavailable))
            .verify(TIMEOUT);
        assertThat(events).isEmpty();
        assertThat(store.load(STORE).block()).isEqualTo(old);

        assertThat(provider(refresher()).token(STORE).block(TIMEOUT).accessToken()).isEqualTo("access-new");
        assertThat(refreshes).hasValue(2);
    }

    @Test
    @DisplayName("A refresh that ends after the grant was deleted gives the caller no token, stores none and reports no refresh")
    void aRefreshOvertakenByADeleteIsNotReportedOrStored() {
        store.save(STORE, token("old", Duration.ofMinutes(1))).block();
        Sinks.One<StoreToken> platform = Sinks.one();

        CompletableFuture<StoreToken> caller = provider(refresher(platform.asMono())).token(STORE).toFuture();
        store.delete(STORE).block();
        platform.tryEmitValue(token("new", Duration.ofHours(2)));

        assertThatThrownBy(caller::join).hasCauseInstanceOf(ReauthorizationRequiredException.class);
        assertThat(store.load(STORE).block()).isNull();
        assertThat(events).isEmpty();
    }

    @Test
    @DisplayName("A refresh that ends after a new authorization gives the caller the new grant and reports no refresh")
    void aRefreshOvertakenByANewAuthorizationYieldsTheNewGrant() {
        store.save(STORE, token("old", Duration.ofMinutes(1))).block();
        Sinks.One<StoreToken> platform = Sinks.one();

        CompletableFuture<StoreToken> caller = provider(refresher(platform.asMono())).token(STORE).toFuture();
        store.save(STORE, token("reauthorized", Duration.ofHours(3))).block();
        platform.tryEmitValue(token("new", Duration.ofHours(2)));

        assertThat(caller.join().accessToken()).isEqualTo("access-reauthorized");
        assertThat(store.load(STORE).block().accessToken()).isEqualTo("access-reauthorized");
        assertThat(events).isEmpty();
    }

    @Test
    @DisplayName("A token store that fails after the platform rotated the pair: kind TOKEN_NOT_SAVED, and the listener hears NOT_SAVED, never REFRESHED")
    void aStoreFailureAfterTheRotationIsItsOwnError() {
        StoreToken old = token("old", Duration.ofMinutes(1));
        IllegalStateException databaseDown = new IllegalStateException("database down");
        // A store over a database that cannot write the rotated pair
        TokenStore failing = new InMemoryTokenStore() {
            @Override
            public Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen,
                                                       Function<StoreToken, Mono<StoreToken>> refresher) {
                return refresher.apply(seen).flatMap(fresh -> Mono.error(databaseDown));
            }
        };
        failing.save(STORE, old).block();
        AccessTokenProvider provider = new AccessTokenProvider(failing, refresher(), List.of(listener), CLOCK);

        StepVerifier.create(provider.token(STORE))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(CommerceException.class).hasCause(databaseDown)
                    .isNotInstanceOf(ReauthorizationRequiredException.class);
                assertThat(((CommerceException) error).kind()).isEqualTo(ErrorKind.TOKEN_NOT_SAVED);
                assertThat(((CommerceException) error).store()).isEqualTo(STORE);
                assertThat(error.getMessage()).doesNotContain("access-new", "refresh-new");
            })
            .verify(TIMEOUT);

        assertThat(refreshes).hasValue(1);
        assertThat(events).extracting(TokenEvent::outcome).containsExactly(TokenEvent.Outcome.NOT_SAVED);
    }

    /**
     * A store over a database whose write the test lets happen or fail. Like a store may, it lets
     * the callers that arrive while a refresh runs share that run.
     */
    private static final class StoreWithAControlledCommit extends InMemoryTokenStore {
        final Sinks.Empty<Void> commit = Sinks.empty();
        final AtomicInteger runs = new AtomicInteger();
        private Mono<StoreToken> running;

        @Override
        public synchronized Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen,
                                                                Function<StoreToken, Mono<StoreToken>> refresher) {
            if (running == null) {
                runs.incrementAndGet();
                running = refresher.apply(seen)
                    .flatMap(fresh -> commit.asMono().then(save(store, fresh)).thenReturn(fresh))
                    .cache();
            }
            return running;
        }
    }

    // Re-review of 2026-12-10: each subscriber had its own view of the rotation, so the outcome and the
    // notification depended on which subscriber the store's shared run happened to belong to
    @Test
    @DisplayName("Two callers of one refresh get the same token, and the listener hears REFRESHED once, after the commit")
    void twoCallersOfOneRefreshShareItsOutcome() throws Exception {
        StoreWithAControlledCommit database = new StoreWithAControlledCommit();
        database.save(STORE, token("old", Duration.ofMinutes(1))).block();
        Sinks.One<StoreToken> platform = Sinks.one();
        AccessTokenProvider provider = new AccessTokenProvider(database, refresher(platform.asMono()), List.of(listener), CLOCK);

        CompletableFuture<StoreToken> first = provider.token(STORE).toFuture();
        CompletableFuture<StoreToken> second = provider.token(STORE).toFuture();

        // The platform rotates the pair; the store has not written it yet
        platform.tryEmitValue(token("new", Duration.ofHours(2)));
        assertThat(first).isNotDone();
        assertThat(second).isNotDone();
        assertThat(events).isEmpty();

        database.commit.tryEmitEmpty();

        assertThat(first.get(10, TimeUnit.SECONDS).accessToken()).isEqualTo("access-new");
        assertThat(second.get(10, TimeUnit.SECONDS)).isSameAs(first.get());
        assertThat(refreshes).hasValue(1);
        assertThat(database.runs).hasValue(1);
        assertThat(events).extracting(TokenEvent::outcome).containsExactly(TokenEvent.Outcome.REFRESHED);
    }

    @Test
    @DisplayName("A commit that fails is TOKEN_NOT_SAVED for every caller of the refresh, and the listener hears NOT_SAVED once")
    void aCommitFailureIsTheSameErrorForEveryCaller() {
        StoreWithAControlledCommit database = new StoreWithAControlledCommit();
        database.save(STORE, token("old", Duration.ofMinutes(1))).block();
        Sinks.One<StoreToken> platform = Sinks.one();
        AccessTokenProvider provider = new AccessTokenProvider(database, refresher(platform.asMono()), List.of(listener), CLOCK);
        IllegalStateException databaseDown = new IllegalStateException("database down");

        CompletableFuture<StoreToken> first = provider.token(STORE).toFuture();
        CompletableFuture<StoreToken> second = provider.refreshRejected(STORE, token("old", Duration.ofMinutes(1))).toFuture();
        CompletableFuture<StoreToken> third = provider.refreshNow(STORE).toFuture();
        platform.tryEmitValue(token("new", Duration.ofHours(2)));
        database.commit.tryEmitError(databaseDown);

        List<Throwable> failures = new ArrayList<>();
        for (CompletableFuture<StoreToken> caller : List.of(first, second, third)) {
            assertThatThrownBy(() -> caller.get(10, TimeUnit.SECONDS)).satisfies(error -> failures.add(error.getCause()));
        }
        assertThat(failures).allSatisfy(failure -> {
            assertThat(failure).isInstanceOf(CommerceException.class).hasCause(databaseDown);
            assertThat(((CommerceException) failure).kind()).isEqualTo(ErrorKind.TOKEN_NOT_SAVED);
        });
        assertThat(failures.get(1)).isSameAs(failures.get(0));
        assertThat(failures.get(2)).isSameAs(failures.get(0));
        assertThat(refreshes).hasValue(1);
        assertThat(events).extracting(TokenEvent::outcome).containsExactly(TokenEvent.Outcome.NOT_SAVED);
    }

    @Test
    @DisplayName("A refresh whose first caller cancels still ends, is stored, and is reported once to the listener and to the caller that waits")
    void aRefreshOutlivesTheCallerThatStartedIt() throws Exception {
        store.save(STORE, token("old", Duration.ofMinutes(1))).block();
        Sinks.One<StoreToken> platform = Sinks.one();
        AccessTokenProvider provider = provider(refresher(platform.asMono()));

        reactor.core.Disposable initiator = provider.token(STORE).subscribe();
        CompletableFuture<StoreToken> waiter = provider.token(STORE).toFuture();
        initiator.dispose();
        platform.tryEmitValue(token("new", Duration.ofHours(2)));

        assertThat(waiter.get(10, TimeUnit.SECONDS).accessToken()).isEqualTo("access-new");
        assertThat(store.load(STORE).block().accessToken()).isEqualTo("access-new");
        assertThat(refreshes).hasValue(1);
        assertThat(events).extracting(TokenEvent::outcome).containsExactly(TokenEvent.Outcome.REFRESHED);
    }

    @Test
    @DisplayName("A refresh whose only caller cancels is still stored and reported")
    void aRefreshWithoutAnyCallerLeftIsStillReported() {
        store.save(STORE, token("old", Duration.ofMinutes(1))).block();
        Sinks.One<StoreToken> platform = Sinks.one();

        provider(refresher(platform.asMono())).token(STORE).subscribe().dispose();
        platform.tryEmitValue(token("new", Duration.ofHours(2)));

        assertThat(store.load(STORE).block().accessToken()).isEqualTo("access-new");
        assertThat(events).extracting(TokenEvent::outcome).containsExactly(TokenEvent.Outcome.REFRESHED);
    }

    @Test
    @DisplayName("A caller that arrives after a refresh ended starts a new one; an old outcome is not handed out again")
    void anEndedRefreshIsNotReused() {
        StoreToken old = token("old", Duration.ofMinutes(1));
        store.save(STORE, old).block();
        CommerceException unavailable = CommerceException.builder(ErrorKind.SERVER, "HTTP 503").httpStatus(503).build();
        AtomicInteger attempt = new AtomicInteger();
        AccessTokenProvider provider = provider(refresher(Mono.defer(() -> attempt.getAndIncrement() == 0
            ? Mono.error(unavailable) : Mono.just(token("new", Duration.ofHours(2))))));

        StepVerifier.create(provider.token(STORE)).expectErrorSatisfies(error -> assertThat(error).isSameAs(unavailable)).verify(TIMEOUT);
        // The same provider, the same token seen: the failure of the first refresh is not the answer
        assertThat(provider.token(STORE).block(TIMEOUT).accessToken()).isEqualTo("access-new");
        assertThat(refreshes).hasValue(2);
    }

    @Test
    @DisplayName("A token store that fails before the platform was asked passes its failure on unchanged")
    void aStoreFailureBeforeTheRefreshIsPassedOn() {
        IllegalStateException databaseDown = new IllegalStateException("database down");
        TokenStore failing = new InMemoryTokenStore() {
            @Override
            public Mono<StoreToken> refreshExclusively(StoreRef store, StoreToken seen,
                                                       Function<StoreToken, Mono<StoreToken>> refresher) {
                return Mono.error(databaseDown);
            }
        };
        failing.save(STORE, token("old", Duration.ofMinutes(1))).block();

        StepVerifier.create(new AccessTokenProvider(failing, refresher(), List.of(listener), CLOCK).token(STORE))
            .expectErrorSatisfies(error -> assertThat(error).isSameAs(databaseDown))
            .verify(TIMEOUT);
        assertThat(refreshes).hasValue(0);
        assertThat(events).isEmpty();
    }

    @Test
    @DisplayName("A store without a token fails with ReauthorizationRequiredException and nothing is refreshed")
    void failsWithoutToken() {
        StepVerifier.create(provider(refresher()).token(STORE))
            .expectErrorSatisfies(error -> {
                assertThat(error).isInstanceOf(ReauthorizationRequiredException.class);
                assertThat(((CommerceException) error).store()).isEqualTo(STORE);
            })
            .verify(TIMEOUT);
        assertThat(refreshes).hasValue(0);
    }

    @Test
    @DisplayName("refreshNow refreshes a token that is still valid")
    void refreshNowIgnoresExpiry() {
        store.save(STORE, token("old", Duration.ofHours(1))).block();

        assertThat(provider(refresher()).refreshNow(STORE).block(TIMEOUT).accessToken()).isEqualTo("access-new");

        assertThat(refreshes).hasValue(1);
        assertThat(store.load(STORE).block().accessToken()).isEqualTo("access-new");
    }

    @Test
    @DisplayName("A token never appears in the text form of a StoreToken")
    void tokenIsNotPrinted() {
        assertThat(token("secret", Duration.ofHours(1)).toString())
            .doesNotContain("access-secret")
            .doesNotContain("refresh-secret")
            .contains("mall.read_product");
    }
}
