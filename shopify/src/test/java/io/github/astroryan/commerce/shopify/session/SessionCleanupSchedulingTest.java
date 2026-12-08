package io.github.astroryan.commerce.shopify.session;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The SDK does not switch on {@code @Scheduled} processing for the application it is used in, and
 * the session store still cleans up, on a scheduler of its own that stops with the context.
 */
class SessionCleanupSchedulingTest {

    private static final String[] SHOPIFY_PROPERTIES = {
        "shopify.api-key=test-api-key",
        "shopify.api-secret-key=test-api-secret",
        "shopify.host-name=test-app.example.com"
    };

    static class ApplicationJob {
        final AtomicInteger runs = new AtomicInteger();

        @Scheduled(fixedDelay = 10)
        void run() {
            runs.incrementAndGet();
        }
    }

    // @TestConfiguration keeps these classes out of the component scan of TestApplication in other tests.
    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ApplicationWithoutScheduling {
        @Bean
        ApplicationJob applicationJob() {
            return new ApplicationJob();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    @EnableScheduling
    static class ApplicationWithScheduling {
        @Bean
        ApplicationJob applicationJob() {
            return new ApplicationJob();
        }
    }

    private ConfigurableApplicationContext start(Class<?> application) {
        return new SpringApplicationBuilder(application)
            .web(WebApplicationType.NONE)
            .properties(SHOPIFY_PROPERTIES)
            .run();
    }

    @Test
    @DisplayName("Should not run an application's @Scheduled method because the SDK is on the classpath")
    void doesNotEnableSchedulingForTheApplication() {
        try (ConfigurableApplicationContext context = start(ApplicationWithoutScheduling.class)) {
            // The SDK is active in this application
            assertThat(context.getBean(SessionStore.class)).isExactlyInstanceOf(InMemorySessionStore.class);

            assertThat(context.getBeanNamesForType(ScheduledAnnotationBeanPostProcessor.class)).isEmpty();
            ApplicationJob job = context.getBean(ApplicationJob.class);
            await().during(Duration.ofMillis(300)).atMost(Duration.ofSeconds(5))
                .until(() -> job.runs.get() == 0);
        }
    }

    @Test
    @DisplayName("Should leave scheduling to the application that enables it")
    void applicationCanEnableSchedulingItself() {
        // The control for the test above: the same job runs once the application asks for scheduling
        try (ConfigurableApplicationContext context = start(ApplicationWithScheduling.class)) {
            ApplicationJob job = context.getBean(ApplicationJob.class);
            await().atMost(Duration.ofSeconds(5)).until(() -> job.runs.get() > 0);
        }
    }

    @Test
    @DisplayName("Should shut the cleanup scheduler down with the application context")
    void shutsCleanupSchedulerDownWithContext() {
        InMemorySessionStore store;
        try (ConfigurableApplicationContext context = start(ApplicationWithoutScheduling.class)) {
            store = context.getBean(InMemorySessionStore.class);
            assertThat(store.isCleanupSchedulerShutDown()).isFalse();
        }
        assertThat(store.isCleanupSchedulerShutDown()).isTrue();
    }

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
