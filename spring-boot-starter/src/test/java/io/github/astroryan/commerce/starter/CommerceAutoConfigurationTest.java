package io.github.astroryan.commerce.starter;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.auth.InMemoryTokenStore;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.shopify.Shopify;
import io.github.astroryan.commerce.shopify.session.SessionStore;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.starter.cafe24.Cafe24AutoConfiguration;
import io.github.astroryan.commerce.starter.cafe24.Cafe24Properties;
import io.github.astroryan.commerce.starter.shopify.ShopifyAutoConfiguration;
import io.github.astroryan.commerce.starter.shopify.ShopifyProperties;
import io.github.astroryan.commerce.starter.shoplineasia.ShoplineAsiaAutoConfiguration;
import io.github.astroryan.commerce.starter.shoplineasia.ShoplineAsiaProperties;
import io.github.astroryan.commerce.starter.shoplineglobal.ShoplineGlobalAutoConfiguration;
import io.github.astroryan.commerce.starter.shoplineglobal.ShoplineGlobalProperties;
import io.github.astroryan.commerce.starter.webhook.PlatformWebhookVerifier;
import io.github.astroryan.commerce.starter.webhook.WebhookController;
import io.github.astroryan.commerce.starter.webhook.WebhookHandler;
import io.github.astroryan.commerce.starter.webhook.WebhookProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.FilteredClassLoader;
import org.springframework.boot.test.context.assertj.AssertableApplicationContext;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.context.runner.WebApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The common part of the starter: which beans exist for which configuration, on which classpath.
 */
class CommerceAutoConfigurationTest {

    private static final String SHOPIFY_PACKAGE = "io.github.astroryan.commerce.shopify";
    private static final String SHOPLINE_GLOBAL_PACKAGE = "io.github.astroryan.commerce.shoplineglobal";
    private static final String SHOPLINE_ASIA_PACKAGE = "io.github.astroryan.commerce.shoplineasia";
    private static final String CAFE24_PACKAGE = "io.github.astroryan.commerce.cafe24";

    private static final String[] SHOPIFY = {"commerce.shopify.client-id=shopify-id", "commerce.shopify.client-secret=shopify-secret"};
    private static final String[] SHOPLINE_GLOBAL = {
        "commerce.shopline-global.app-key=global-key", "commerce.shopline-global.app-secret=global-secret"};
    private static final String[] SHOPLINE_ASIA = {"commerce.shopline-asia.user-agent=my-handle"};
    private static final String[] CAFE24 = {"commerce.cafe24.client-id=cafe24-id", "commerce.cafe24.client-secret=cafe24-secret"};

    private static final AutoConfigurations STARTER = AutoConfigurations.of(CommerceAutoConfiguration.class,
        ShopifyAutoConfiguration.class, ShoplineGlobalAutoConfiguration.class, ShoplineAsiaAutoConfiguration.class,
        Cafe24AutoConfiguration.class);

    private final ApplicationContextRunner runner = new ApplicationContextRunner().withConfiguration(STARTER);

    private final ListAppender<ILoggingEvent> log = new ListAppender<>();
    private final Logger logger = (Logger) LoggerFactory.getLogger(CommerceAutoConfiguration.class);

    @BeforeEach
    void captureTheLog() {
        log.start();
        logger.addAppender(log);
    }

    @AfterEach
    void releaseTheLog() {
        logger.detachAppender(log);
    }

    private List<String> warnings() {
        return log.list.stream().filter(event -> event.getLevel() == Level.WARN).map(ILoggingEvent::getFormattedMessage).toList();
    }

    @Configuration(proxyBeanMethods = false)
    static class TokenStoreOfTheApplication {
        @Bean
        TokenStore sharedTokenStore() {
            // Stands for a store over the application's database
            return Mockito.mock(TokenStore.class);
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class ListenersOfTheApplication {
        @Bean
        CommerceListener firstListener() {
            return new CommerceListener() {
            };
        }

        @Bean
        CommerceListener secondListener() {
            return new CommerceListener() {
            };
        }
    }

    private static void assertNoSdkBean(AssertableApplicationContext context) {
        assertThat(context).hasNotFailed();
        for (Class<?> type : List.of(CommerceAutoConfiguration.class, CommerceRuntime.class, Commerce.class, TokenStore.class,
                CommerceAdapter.class, PlatformWebhookVerifier.class, WebhookController.class, WebhookHandler.class,
                WebhookProperties.class, ObjectMapper.class,
                Shopify.class, ShoplineGlobal.class, ShoplineAsia.class, Cafe24.class, SessionStore.class,
                ShopifyProperties.class, ShoplineGlobalProperties.class, ShoplineAsiaProperties.class, Cafe24Properties.class,
                ShopifyAutoConfiguration.class, ShoplineGlobalAutoConfiguration.class, ShoplineAsiaAutoConfiguration.class,
                Cafe24AutoConfiguration.class)) {
            assertThat(context.getBeanNamesForType(type)).as("beans of %s", type.getSimpleName()).isEmpty();
        }
    }

    @Test
    @DisplayName("Should register no bean of the SDK when no commerce.* property is set, with every module on the classpath")
    void noCommercePropertyNoSdkBean() {
        runner.run(CommerceAutoConfigurationTest::assertNoSdkBean);
        // Properties that are no credentials, and the keys of the 1.x starter, switch nothing on
        runner.withPropertyValues("commerce.shopify.scopes=read_products", "commerce.cafe24.redirect-uri=https://app.example/cb",
                "commerce.webhook.enabled=true", "shopify.api-key=legacy-key", "shopify.enabled=true")
            .run(CommerceAutoConfigurationTest::assertNoSdkBean);
    }

    @Test
    @DisplayName("Should start with only the Cafe24 module on the classpath and register no Shopify or SHOPLINE bean")
    void onlyCafe24OnTheClasspath() {
        runner.withClassLoader(new FilteredClassLoader(SHOPIFY_PACKAGE, SHOPLINE_GLOBAL_PACKAGE, SHOPLINE_ASIA_PACKAGE))
            // The other platforms are configured too: their modules are missing, so nothing of them may load
            .withPropertyValues(CAFE24).withPropertyValues(SHOPIFY).withPropertyValues(SHOPLINE_GLOBAL).withPropertyValues(SHOPLINE_ASIA)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(Cafe24.class);
                assertThat(context.getBean(Commerce.class).platforms()).containsExactly(Platform.CAFE24);
                assertThat(context).hasSingleBean(CommerceRuntime.class);

                assertThat(context.getBeanNamesForType(ShopifyAutoConfiguration.class)).isEmpty();
                assertThat(context.getBeanNamesForType(ShopifyProperties.class)).isEmpty();
                assertThat(context.getBeanNamesForType(ShoplineGlobalAutoConfiguration.class)).isEmpty();
                assertThat(context.getBeanNamesForType(ShoplineAsiaAutoConfiguration.class)).isEmpty();
                assertThat(context.getBeanDefinitionNames()).noneMatch(name -> name.toLowerCase().contains("shopify"))
                    .noneMatch(name -> name.toLowerCase().contains("shopline"));
            });
    }

    @Test
    @DisplayName("Should start with only the Shopify module on the classpath and register no Cafe24 or SHOPLINE bean")
    void onlyShopifyOnTheClasspath() {
        runner.withClassLoader(new FilteredClassLoader(CAFE24_PACKAGE, SHOPLINE_GLOBAL_PACKAGE, SHOPLINE_ASIA_PACKAGE))
            .withPropertyValues(CAFE24).withPropertyValues(SHOPIFY).withPropertyValues(SHOPLINE_GLOBAL).withPropertyValues(SHOPLINE_ASIA)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context).hasSingleBean(Shopify.class);
                assertThat(context.getBean(Commerce.class).platforms()).containsExactly(Platform.SHOPIFY);

                assertThat(context.getBeanNamesForType(Cafe24AutoConfiguration.class)).isEmpty();
                assertThat(context.getBeanNamesForType(Cafe24Properties.class)).isEmpty();
                assertThat(context.getBeanDefinitionNames()).noneMatch(name -> name.toLowerCase().contains("cafe24"))
                    .noneMatch(name -> name.toLowerCase().contains("shopline"));
            });
    }

    @Test
    @DisplayName("Should register no bean of the SDK when no platform module is on the classpath, whatever is configured")
    void noModuleOnTheClasspath() {
        runner.withClassLoader(new FilteredClassLoader(SHOPIFY_PACKAGE, SHOPLINE_GLOBAL_PACKAGE, SHOPLINE_ASIA_PACKAGE, CAFE24_PACKAGE))
            .withPropertyValues(CAFE24).withPropertyValues(SHOPIFY).withPropertyValues(SHOPLINE_GLOBAL).withPropertyValues(SHOPLINE_ASIA)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBeanNamesForType(CommerceAutoConfiguration.class)).isEmpty();
                assertThat(context.getBeanNamesForType(CommerceRuntime.class)).isEmpty();
                assertThat(context.getBeanNamesForType(Commerce.class)).isEmpty();
            });
    }

    @Test
    @DisplayName("Should give the four platforms one runtime, one token store and one Commerce")
    void fourPlatformsShareTheCommonBeans() {
        runner.withPropertyValues(CAFE24).withPropertyValues(SHOPIFY).withPropertyValues(SHOPLINE_GLOBAL).withPropertyValues(SHOPLINE_ASIA)
            .withUserConfiguration(ListenersOfTheApplication.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(Commerce.class).platforms()).containsExactlyInAnyOrder(Platform.values());
                assertThat(context).hasSingleBean(CommerceRuntime.class).hasSingleBean(TokenStore.class);

                CommerceRuntime runtime = context.getBean(CommerceRuntime.class);
                assertThat(runtime.tokenStore()).isSameAs(context.getBean(TokenStore.class)).isInstanceOf(InMemoryTokenStore.class);
                assertThat(runtime.listeners()).containsExactlyInAnyOrder(
                    context.getBean("firstListener", CommerceListener.class), context.getBean("secondListener", CommerceListener.class));
                assertThat(context.getBean(CommerceAutoConfiguration.COMMERCE_OBJECT_MAPPER, ObjectMapper.class)).isSameAs(runtime.mapper());

                assertThat(context.getBeansOfType(PlatformWebhookVerifier.class).values()).extracting(PlatformWebhookVerifier::platform)
                    .containsExactlyInAnyOrder(Platform.values());
            });
    }

    @Test
    @DisplayName("Should fail to start with a message that names the missing keys when a platform is configured in part")
    void partialConfigurationNamesTheMissingKeys() {
        runner.withPropertyValues("commerce.shopline-global.app-key=global-key").run(context -> assertThat(context.getStartupFailure())
            .rootCause().isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("SHOPLINE global").hasMessageContaining("commerce.shopline-global.app-secret")
            .hasMessageNotContaining("commerce.shopline-global.app-key").hasMessageContaining("commerce.shopline-global.enabled=false"));

        // An app's credentials without the User-Agent every request needs
        runner.withPropertyValues("commerce.shopline-asia.client-id=client", "commerce.shopline-asia.client-secret=secret")
            .run(context -> assertThat(context.getStartupFailure())
                .rootCause().isInstanceOf(IllegalStateException.class).hasMessageContaining("commerce.shopline-asia.user-agent"));

        runner.withPropertyValues("commerce.cafe24.client-secret=cafe24-secret").run(context -> assertThat(context.getStartupFailure())
            .rootCause().isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("commerce.cafe24.client-id").hasMessageNotContaining("commerce.cafe24.client-secret"));

        runner.withPropertyValues("commerce.cafe24.enabled=true").run(context -> assertThat(context.getStartupFailure())
            .rootCause().isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("commerce.cafe24.client-id").hasMessageContaining("commerce.cafe24.client-secret"));

        // A complete platform does not excuse a partial one
        runner.withPropertyValues(SHOPIFY).withPropertyValues("commerce.cafe24.client-id=cafe24-id")
            .run(context -> assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("commerce.cafe24.client-secret"));
    }

    @Test
    @DisplayName("Should leave a platform out when its enabled key is false, also with complete properties")
    void switchedOffPlatformsStayOut() {
        runner.withPropertyValues(CAFE24).withPropertyValues(SHOPIFY).withPropertyValues(SHOPLINE_GLOBAL).withPropertyValues(SHOPLINE_ASIA)
            .withPropertyValues("commerce.shopline-global.enabled=false", "commerce.shopline-asia.enabled=false", "commerce.cafe24.enabled=false")
            .run(context -> {
                assertThat(context).hasNotFailed();
                assertThat(context.getBean(Commerce.class).platforms()).containsExactly(Platform.SHOPIFY);
                assertThat(context).doesNotHaveBean(ShoplineGlobal.class).doesNotHaveBean(ShoplineAsia.class).doesNotHaveBean(Cafe24.class);
            });

        runner.withPropertyValues(CAFE24).withPropertyValues("commerce.cafe24.enabled=false")
            .run(CommerceAutoConfigurationTest::assertNoSdkBean);
    }

    @Test
    @DisplayName("Should keep tokens in the TokenStore the application defines, and use the runtime it defines")
    void usesTheStoreAndTheRuntimeOfTheApplication() {
        runner.withPropertyValues(SHOPLINE_GLOBAL).withUserConfiguration(TokenStoreOfTheApplication.class).run(context -> {
            assertThat(context.getBeansOfType(TokenStore.class)).containsOnlyKeys("sharedTokenStore");
            assertThat(context.getBean(CommerceRuntime.class).tokenStore()).isSameAs(context.getBean("sharedTokenStore"));
        });

        CommerceRuntime own = CommerceRuntime.builder().build();
        runner.withPropertyValues(SHOPLINE_GLOBAL).withBean("ownRuntime", CommerceRuntime.class, () -> own).run(context -> {
            assertThat(context.getBeansOfType(CommerceRuntime.class)).containsOnlyKeys("ownRuntime");
            assertThat(context).doesNotHaveBean(TokenStore.class);
            assertThat(context.getBean(CommerceAutoConfiguration.COMMERCE_OBJECT_MAPPER)).isSameAs(own.mapper());
        });
    }

    @Test
    @DisplayName("Should warn once at start-up when Cafe24 is active on the in-memory token store")
    void warnsOnceAboutCafe24OnTheInMemoryStore() {
        runner.withPropertyValues(CAFE24).withPropertyValues(SHOPIFY).run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(warnings()).hasSize(1);
            assertThat(warnings().get(0)).contains("Cafe24", "InMemoryTokenStore", "TokenStore bean", "refreshExclusively");
        });
    }

    @Test
    @DisplayName("Should not warn when the application defines its TokenStore, or when Cafe24 is not active")
    void doesNotWarnWithoutCause() {
        runner.withPropertyValues(CAFE24).withUserConfiguration(TokenStoreOfTheApplication.class).run(context -> {
            assertThat(context).hasSingleBean(Cafe24.class);
            assertThat(warnings()).isEmpty();
        });
        runner.withPropertyValues(SHOPIFY).withPropertyValues(SHOPLINE_GLOBAL).withPropertyValues(SHOPLINE_ASIA).run(context -> {
            assertThat(context.getBean(CommerceRuntime.class).tokenStore()).isInstanceOf(InMemoryTokenStore.class);
            assertThat(warnings()).isEmpty();
        });
        runner.withPropertyValues(CAFE24).withPropertyValues("commerce.cafe24.enabled=false").withPropertyValues(SHOPIFY)
            .run(context -> assertThat(warnings()).isEmpty());
    }

    @Test
    @DisplayName("Should register the webhook endpoint only when it is switched on, and only in a servlet application")
    void theWebhookEndpointIsOptIn() {
        WebApplicationContextRunner servlet = new WebApplicationContextRunner().withConfiguration(STARTER).withPropertyValues(SHOPIFY);

        servlet.run(context -> assertThat(context).doesNotHaveBean(WebhookController.class).doesNotHaveBean(WebhookProperties.class));
        servlet.withPropertyValues("commerce.webhook.enabled=false")
            .run(context -> assertThat(context).doesNotHaveBean(WebhookController.class));
        servlet.withPropertyValues("commerce.webhook.enabled=true")
            .run(context -> assertThat(context).hasSingleBean(WebhookController.class));

        // Not a web application: nothing could reach the endpoint
        runner.withPropertyValues(SHOPIFY).withPropertyValues("commerce.webhook.enabled=true")
            .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(WebhookController.class));
    }
}
