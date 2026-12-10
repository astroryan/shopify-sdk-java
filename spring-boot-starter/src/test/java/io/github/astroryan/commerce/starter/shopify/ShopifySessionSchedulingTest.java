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
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.Trigger;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.ScheduledAnnotationBeanPostProcessor;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Delayed;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The SDK must not turn on a feature of the application that uses it (review finding 6): the session
 * store cleans up on a scheduler of its own, and {@code @Scheduled} methods of the application run
 * only when the application enables scheduling.
 *
 * <p>No test here waits for time to pass. The application's scheduler is {@link ManualTaskScheduler},
 * which keeps what Spring hands it and runs nothing by itself: whether the job was scheduled is read
 * from it, and the job runs when the test says so.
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

    /** The scheduler of the application: it records every task it is given and starts no thread. */
    static class ManualTaskScheduler implements TaskScheduler {

        record Task(Runnable runnable, Duration fixedDelay) {
        }

        final List<Task> tasks = new CopyOnWriteArrayList<>();

        @Override
        public ScheduledFuture<?> schedule(Runnable task, Trigger trigger) {
            return keep(task, null);
        }

        @Override
        public ScheduledFuture<?> schedule(Runnable task, Instant startTime) {
            return keep(task, null);
        }

        @Override
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, Instant startTime, Duration period) {
            return keep(task, null);
        }

        @Override
        public ScheduledFuture<?> scheduleAtFixedRate(Runnable task, Duration period) {
            return keep(task, null);
        }

        @Override
        public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, Instant startTime, Duration delay) {
            return keep(task, delay);
        }

        @Override
        public ScheduledFuture<?> scheduleWithFixedDelay(Runnable task, Duration delay) {
            return keep(task, delay);
        }

        private ScheduledFuture<?> keep(Runnable runnable, Duration fixedDelay) {
            tasks.add(new Task(runnable, fixedDelay));
            return new NeverDone();
        }
    }

    /** What the manual scheduler answers with: a task that is never run by the scheduler. */
    private static final class NeverDone implements ScheduledFuture<Object> {
        private volatile boolean cancelled;

        @Override
        public long getDelay(TimeUnit unit) {
            return 0;
        }

        @Override
        public int compareTo(Delayed other) {
            return 0;
        }

        @Override
        public boolean cancel(boolean mayInterruptIfRunning) {
            cancelled = true;
            return true;
        }

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public boolean isDone() {
            return cancelled;
        }

        @Override
        public Object get() {
            return null;
        }

        @Override
        public Object get(long timeout, TimeUnit unit) {
            return null;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class ApplicationWithoutScheduling {
        @Bean
        ApplicationJob applicationJob() {
            return new ApplicationJob();
        }

        @Bean
        ManualTaskScheduler taskScheduler() {
            return new ManualTaskScheduler();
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

        @Bean
        ManualTaskScheduler taskScheduler() {
            return new ManualTaskScheduler();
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
            // Nothing handed the job, or anything else, to the application's scheduler: it can never run.
            // (Before, the test waited 300 ms of real time and saw no run.)
            assertThat(context.getBean(ManualTaskScheduler.class).tasks).isEmpty();
            assertThat(context.getBean(ApplicationJob.class).runs.get()).isZero();
        }
    }

    @Test
    @DisplayName("Should leave scheduling to the application that enables it")
    void applicationCanEnableSchedulingItself() {
        // The control for the test above: the same job reaches the same scheduler once the application asks for scheduling
        try (ConfigurableApplicationContext context = start(ApplicationWithScheduling.class)) {
            ApplicationJob job = context.getBean(ApplicationJob.class);
            List<ManualTaskScheduler.Task> tasks = context.getBean(ManualTaskScheduler.class).tasks;

            assertThat(tasks).as("the application's one @Scheduled method, and nothing of the SDK").hasSize(1);
            assertThat(tasks.get(0).fixedDelay()).isEqualTo(Duration.ofMillis(10));
            assertThat(job.runs.get()).as("the manual scheduler has not run it").isZero();
            // What a real scheduler does after the delay
            tasks.get(0).runnable().run();
            tasks.get(0).runnable().run();
            assertThat(job.runs.get()).isEqualTo(2);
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
