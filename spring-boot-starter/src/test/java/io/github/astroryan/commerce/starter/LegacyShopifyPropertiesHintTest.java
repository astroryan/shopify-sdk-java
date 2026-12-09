package io.github.astroryan.commerce.starter;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.shopify.Shopify;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The hint for an application that was upgraded to 2.0 with the property names of 1.x (the owner's
 * decision of 2026-12-09 on report 40, question 5). The applications here start as a real one does,
 * so the listener comes from {@code META-INF/spring.factories}.
 */
class LegacyShopifyPropertiesHintTest {

    @TestConfiguration(proxyBeanMethods = false)
    @EnableAutoConfiguration
    static class Application {
    }

    private final ListAppender<ILoggingEvent> log = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(LegacyShopifyPropertiesHint.class);

    @BeforeEach
    void capture() {
        // A starting application sets the logging up anew, which would take the appender of this test away
        System.setProperty(LoggingSystem.SYSTEM_PROPERTY, LoggingSystem.NONE);
        log.start();
        logger.addAppender(log);
    }

    @AfterEach
    void release() {
        logger.detachAppender(log);
        System.clearProperty(LoggingSystem.SYSTEM_PROPERTY);
    }

    private ConfigurableApplicationContext start(String... properties) {
        return new SpringApplicationBuilder(Application.class).web(WebApplicationType.NONE).properties(properties).run();
    }

    private List<String> warnings() {
        return log.list.stream().filter(event -> event.getLevel() == Level.WARN).map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Test
    @DisplayName("Should log one hint that names the legacy keys and the new ones, and no value")
    void logsOneHintForLegacyKeys() {
        try (ConfigurableApplicationContext context = start("shopify.api-key=legacy-key-value",
            "shopify.api-secret-key=legacy-secret-value", "shopify.webhook.enabled=true")) {
            assertThat(warnings()).hasSize(1);
            assertThat(warnings().get(0)).contains("3 properties", "shopify.api-key, shopify.api-secret-key, shopify.webhook.enabled",
                    "commerce.shopify.client-id", "commerce.shopify.client-secret")
                .doesNotContain("legacy-key-value", "legacy-secret-value");
            // The old keys still configure nothing: the hint is all the SDK does with them
            assertThat(context.getBeanNamesForType(Shopify.class)).isEmpty();
            assertThat(context.getBeanNamesForType(Commerce.class)).isEmpty();
            assertThat(context.getBeanNamesForType(LegacyShopifyPropertiesHint.class)).as("a listener, not a bean").isEmpty();
        }
    }

    @Test
    @DisplayName("Should also log the hint beside the new keys, because the old ones are still not read")
    void logsTheHintBesideTheNewKeys() {
        try (ConfigurableApplicationContext context = start("shopify.api-version=2024-01",
            "commerce.shopify.client-id=id", "commerce.shopify.client-secret=secret")) {
            assertThat(context.getBeanNamesForType(Shopify.class)).hasSize(1);
            assertThat(warnings()).hasSize(1);
            // the one legacy key, and none of the new ones, is listed as legacy
            assertThat(warnings().get(0)).contains("a property of the 1.x starter: shopify.api-version. ");
        }
    }

    @Test
    @DisplayName("Should log nothing without a legacy key")
    void logsNothingWithoutLegacyKeys() {
        try (ConfigurableApplicationContext context = start("commerce.shopify.client-id=id", "commerce.shopify.client-secret=secret")) {
            assertThat(context.getBeanNamesForType(Shopify.class)).hasSize(1);
            assertThat(warnings()).isEmpty();
        }
        try (ConfigurableApplicationContext context = start()) {
            assertThat(context.getBeanNamesForType(Shopify.class)).isEmpty();
            assertThat(warnings()).isEmpty();
        }
    }
}
