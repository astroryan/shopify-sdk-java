package io.github.astroryan.commerce.starter.shopify;

import io.github.astroryan.commerce.shopify.session.InMemorySessionStore;
import io.github.astroryan.commerce.shopify.session.SessionStore;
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
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * The SDK must not turn on a feature of the application that uses it (review finding 6): the session
 * store cleans up on a scheduler of its own, and {@code @Scheduled} methods of the application run
 * only when the application enables scheduling.
 */
class ShopifySessionSchedulingTest {

    private static final String[] SHOPIFY_PROPERTIES = {
        "commerce.shopify.client-id=test-client-id",
        "commerce.shopify.client-secret=test-client-secret"
    };

    static class ApplicationJob {
        final AtomicInteger runs = new AtomicInteger();

        @Scheduled(fixedDelay = 10)
        void run() {
            runs.incrementAndGet();
        }
    }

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
}
