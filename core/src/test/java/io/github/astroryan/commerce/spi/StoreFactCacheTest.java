package io.github.astroryan.commerce.spi;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** What an adapter read about a store is trusted for a limited time, on a clock the test moves. */
class StoreFactCacheTest {

    private static final StoreRef STORE = StoreRef.of(Platform.SHOPIFY, "acme.myshopify.com");
    private static final StoreRef OTHER = StoreRef.of(Platform.SHOPIFY, "other.myshopify.com");

    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-09T10:00:00Z"));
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
    private final StoreFactCache<String> currencies = new StoreFactCache<>(clock, StoreFactCache.STORE_CURRENCY_MAX_AGE);
    private final AtomicInteger reads = new AtomicInteger();
    private volatile String storeCurrency = "USD";

    private Mono<String> currency(StoreRef store) {
        return currencies.get(store, () -> Mono.fromSupplier(() -> {
            reads.incrementAndGet();
            return storeCurrency;
        }));
    }

    @Test
    @DisplayName("A value is read once, kept for five minutes, and read again with the first use after that")
    void readsAgainAfterTheMaximumAge() {
        assertThat(currency(STORE).block()).isEqualTo("USD");
        // The merchant changes the store's currency
        storeCurrency = "EUR";

        now.updateAndGet(instant -> instant.plus(Duration.ofMinutes(4)).plusSeconds(59));
        assertThat(currency(STORE).block()).as("still trusted").isEqualTo("USD");
        assertThat(reads).hasValue(1);

        now.updateAndGet(instant -> instant.plusSeconds(1));
        assertThat(currency(STORE).block()).as("five minutes old: read again").isEqualTo("EUR");
        assertThat(currency(STORE).block()).isEqualTo("EUR");
        assertThat(reads).hasValue(2);
    }

    @Test
    @DisplayName("Each store has its own value and its own age")
    void keepsOneValuePerStore() {
        currency(STORE).block();
        now.updateAndGet(instant -> instant.plus(Duration.ofMinutes(3)));
        currency(OTHER).block();
        now.updateAndGet(instant -> instant.plus(Duration.ofMinutes(3)));

        currency(STORE).block();
        currency(OTHER).block();

        assertThat(reads).hasValue(3);
    }

    @Test
    @DisplayName("Callers that ask while a read is under way share it")
    void sharesAReadInFlight() {
        Sinks.One<String> platform = Sinks.one();
        AtomicInteger started = new AtomicInteger();

        CompletableFuture<String> first = currencies.get(STORE, () -> {
            started.incrementAndGet();
            return platform.asMono();
        }).toFuture();
        CompletableFuture<String> second = currencies.get(STORE, () -> {
            started.incrementAndGet();
            return platform.asMono();
        }).toFuture();
        platform.tryEmitValue("KRW");

        assertThat(first.join()).isEqualTo("KRW");
        assertThat(second.join()).isEqualTo("KRW");
        assertThat(started).hasValue(1);
    }

    @Test
    @DisplayName("A read that fails or finds nothing is not kept: the next use reads again")
    void keepsNoFailureAndNoEmptyRead() {
        IllegalStateException down = new IllegalStateException("down");
        assertThatThrownBy(() -> currencies.get(STORE, () -> Mono.error(down)).block()).isSameAs(down);
        assertThat(currencies.get(STORE, Mono::<String>empty).block()).isNull();

        assertThat(currency(STORE).block()).isEqualTo("USD");
        assertThat(reads).hasValue(1);
    }
}
