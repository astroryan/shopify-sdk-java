package io.github.astroryan.commerce.shopify.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The session store cleans up on a scheduler of its own (review finding 6). That the SDK does not turn
 * on scheduling for the application is tested with the auto-configuration, in the starter
 * ({@code ShopifySessionSchedulingTest}).
 */
class SessionCleanupSchedulingTest {

    @Test
    @DisplayName("Should remove expired sessions on the store's own scheduler")
    void cleanupRunsOnOwnScheduler() {
        InMemorySessionStore store = new InMemorySessionStore(50);
        store.init();
        try {
            store.storeSession(session("expired", Instant.now().minusSeconds(60))).block();
            store.storeSession(session("valid", Instant.now().plusSeconds(3600))).block();

            // Nothing in this test calls the cleanup: only the scheduler of the store can remove the session
            await().atMost(Duration.ofSeconds(5)).untilAsserted(() ->
                assertThat(store.getAllSessions()).extracting(ShopifySession::getId).containsExactly("valid"));
            assertThat(store.getCurrentSessionCount()).isEqualTo(1);
        } finally {
            store.destroy();
        }
        assertThat(store.isCleanupSchedulerShutDown()).isTrue();
    }

    private ShopifySession session(String id, Instant expiresAt) {
        return ShopifySession.builder()
            .id(id)
            .shop("test-shop.myshopify.com")
            .isOnline(true)
            .accessToken("test-token")
            .expiresAt(expiresAt)
            .build();
    }
}
