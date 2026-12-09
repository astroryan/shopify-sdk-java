package io.github.astroryan.commerce.auth;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class InMemoryTokenStoreTest {

    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com");
    private static final StoreRef OTHER = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");

    private final InMemoryTokenStore store = new InMemoryTokenStore();

    @Test
    @DisplayName("Should keep one token per store, and none after delete")
    void savesLoadsAndDeletes() {
        StepVerifier.create(store.load(STORE)).expectComplete().verify(TIMEOUT);

        store.save(STORE, StoreToken.nonExpiring("a")).block();
        store.save(OTHER, StoreToken.nonExpiring("b")).block();
        assertThat(store.load(STORE).block().accessToken()).isEqualTo("a");
        assertThat(store.load(OTHER).block().accessToken()).isEqualTo("b");

        store.delete(STORE).block();
        StepVerifier.create(store.load(STORE)).expectComplete().verify(TIMEOUT);
        assertThat(store.load(OTHER).block().accessToken()).isEqualTo("b");
    }

    @Test
    @DisplayName("refreshExclusively: runs the refresher on the stored token and saves the result")
    void refreshesAndSaves() {
        StoreToken old = StoreToken.nonExpiring("old");
        store.save(STORE, old).block();

        StoreToken result = store.refreshExclusively(STORE, old, current -> {
            assertThat(current).isSameAs(old);
            return Mono.just(StoreToken.nonExpiring("new"));
        }).block(TIMEOUT);

        assertThat(result.accessToken()).isEqualTo("new");
        assertThat(store.load(STORE).block().accessToken()).isEqualTo("new");
    }

    @Test
    @DisplayName("refreshExclusively: a caller that saw an older token gets the stored one and the refresher is not called")
    void returnsTokenRefreshedByAnotherCaller() {
        store.save(STORE, StoreToken.nonExpiring("new")).block();
        AtomicInteger refreshes = new AtomicInteger();

        StoreToken result = store.refreshExclusively(STORE, StoreToken.nonExpiring("old"), current -> {
            refreshes.incrementAndGet();
            return Mono.just(StoreToken.nonExpiring("newer"));
        }).block(TIMEOUT);

        assertThat(result.accessToken()).isEqualTo("new");
        assertThat(refreshes).hasValue(0);
    }

    @Test
    @DisplayName("refreshExclusively: a failed refresh leaves the stored token, and the next call runs the refresher again")
    void failedRefreshLeavesToken() {
        StoreToken old = StoreToken.nonExpiring("old");
        store.save(STORE, old).block();

        StepVerifier.create(store.refreshExclusively(STORE, old, current -> Mono.error(new IllegalStateException("down"))))
            .expectError(IllegalStateException.class)
            .verify(TIMEOUT);
        assertThat(store.load(STORE).block()).isSameAs(old);

        assertThat(store.refreshExclusively(STORE, old, current -> Mono.just(StoreToken.nonExpiring("new")))
            .block(TIMEOUT).accessToken()).isEqualTo("new");
    }

    @Test
    @DisplayName("refreshExclusively: a refresh that ends after the grant was deleted does not bring it back")
    void aRefreshThatEndsAfterADeleteDoesNotResurrectTheToken() {
        StoreToken old = StoreToken.nonExpiring("old");
        store.save(STORE, old).block();
        Sinks.One<StoreToken> platform = Sinks.one();

        CompletableFuture<StoreToken> refresh = store.refreshExclusively(STORE, old, current -> platform.asMono()).toFuture();
        // The merchant uninstalls the app while the platform answers the refresh
        store.delete(STORE).block();
        platform.tryEmitValue(StoreToken.nonExpiring("refreshed"));

        assertThat(refresh.join()).as("the store has no token any more").isNull();
        StepVerifier.create(store.load(STORE)).expectComplete().verify(TIMEOUT);
    }

    @Test
    @DisplayName("refreshExclusively: a refresh that ends after a new authorization was saved does not overwrite it")
    void aRefreshThatEndsAfterANewAuthorizationDoesNotOverwriteIt() {
        StoreToken old = StoreToken.nonExpiring("old");
        StoreToken reauthorized = StoreToken.nonExpiring("reauthorized");
        store.save(STORE, old).block();
        Sinks.One<StoreToken> platform = Sinks.one();

        CompletableFuture<StoreToken> refresh = store.refreshExclusively(STORE, old, current -> platform.asMono()).toFuture();
        store.save(STORE, reauthorized).block();
        platform.tryEmitValue(StoreToken.nonExpiring("refreshed"));

        // The caller is given the token that is stored now
        assertThat(refresh.join()).isEqualTo(reauthorized);
        assertThat(store.load(STORE).block()).isEqualTo(reauthorized);
    }

    @Test
    @DisplayName("deleteIfUnchanged: deletes the token it names and leaves one that replaced it")
    void deletesOnlyTheTokenNamed() {
        StoreToken revoked = StoreToken.nonExpiring("revoked");
        store.save(STORE, StoreToken.nonExpiring("newer")).block();

        assertThat(store.deleteIfUnchanged(STORE, revoked).block()).isFalse();
        assertThat(store.load(STORE).block().accessToken()).isEqualTo("newer");
        assertThat(store.deleteIfUnchanged(OTHER, revoked).block()).isFalse();

        store.save(STORE, revoked).block();
        assertThat(store.deleteIfUnchanged(STORE, StoreToken.nonExpiring("revoked")).block()).isTrue();
        StepVerifier.create(store.load(STORE)).expectComplete().verify(TIMEOUT);
    }

    @Test
    @DisplayName("refreshExclusively: completes empty for a store without a token")
    void emptyWithoutToken() {
        StepVerifier.create(store.refreshExclusively(STORE, StoreToken.nonExpiring("old"),
                current -> Mono.just(StoreToken.nonExpiring("new"))))
            .expectComplete()
            .verify(TIMEOUT);
    }
}
