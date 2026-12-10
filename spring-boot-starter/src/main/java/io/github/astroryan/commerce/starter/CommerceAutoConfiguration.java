package io.github.astroryan.commerce.starter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.auth.InMemoryTokenStore;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.observe.CommerceListener;
import io.github.astroryan.commerce.spi.CommerceAdapter;
import io.github.astroryan.commerce.starter.webhook.PlatformWebhookVerifier;
import io.github.astroryan.commerce.starter.webhook.WebhookController;
import io.github.astroryan.commerce.starter.webhook.WebhookHandler;
import io.github.astroryan.commerce.starter.webhook.WebhookProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * What the platforms of one application share: the {@link CommerceRuntime} with its token store and
 * listeners, the SDK's JSON mapper, the unified entry {@link Commerce} over the adapter of every
 * active platform, and the webhook endpoint. It registers its beans only when at least one platform
 * is active ({@link CommercePlatformCondition}): an application without any {@code commerce.*}
 * property gets no bean of the SDK.
 *
 * <p>Nothing here turns on a feature of the application: no scheduling, no component scan, and the
 * application's own {@code ObjectMapper} stays the one that is injected by type.
 */
@AutoConfiguration(beforeName = {
    "io.github.astroryan.commerce.starter.shopify.ShopifyAutoConfiguration",
    "io.github.astroryan.commerce.starter.shoplineglobal.ShoplineGlobalAutoConfiguration",
    "io.github.astroryan.commerce.starter.shoplineasia.ShoplineAsiaAutoConfiguration",
    "io.github.astroryan.commerce.starter.cafe24.Cafe24AutoConfiguration"})
@ConditionalOnCommercePlatform
@EnableConfigurationProperties(CommerceHttpProperties.class)
public class CommerceAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(CommerceAutoConfiguration.class);

    /** The name of the SDK's mapper bean, for an injection point that wants it: {@code @Qualifier(COMMERCE_OBJECT_MAPPER)}. */
    public static final String COMMERCE_OBJECT_MAPPER = "commerceObjectMapper";

    /**
     * Keeps the stores' tokens in memory when the application defines no {@link TokenStore}. That is
     * right for one application instance whose stores may authorize again after a restart, and for
     * nothing else: an application with more than one instance defines a {@code TokenStore} bean over
     * its shared storage that holds a lock per store during {@code refreshExclusively}.
     */
    @Bean
    @ConditionalOnMissingBean({TokenStore.class, CommerceRuntime.class})
    public TokenStore commerceTokenStore() {
        return new InMemoryTokenStore();
    }

    /** The one runtime of the application, on its {@link TokenStore} and reporting to every {@link CommerceListener} bean. */
    @Bean(destroyMethod = "close")
    @ConditionalOnMissingBean
    public CommerceRuntime commerceRuntime(TokenStore tokenStore, ObjectProvider<CommerceListener> listeners,
                                           CommerceHttpProperties http) {
        CommerceRuntime.Builder runtime = CommerceRuntime.builder().tokenStore(tokenStore)
            .maxResponseBytes(http.getMaxResponseSize().toBytes());
        listeners.orderedStream().forEach(runtime::listener);
        return runtime.build();
    }

    /**
     * The mapper the SDK reads and writes with, for code of the application that handles the SDK's
     * types. It is no default candidate: an {@code ObjectMapper} injected by type is still the
     * application's, and Spring Boot still creates its own.
     */
    @Bean(name = COMMERCE_OBJECT_MAPPER, defaultCandidate = false)
    @ConditionalOnMissingBean(name = COMMERCE_OBJECT_MAPPER)
    public ObjectMapper commerceObjectMapper(CommerceRuntime commerceRuntime) {
        return commerceRuntime.mapper();
    }

    /** The unified API over the adapter of every active platform. */
    @Bean
    @ConditionalOnMissingBean
    public Commerce commerce(ObjectProvider<CommerceAdapter> adapters) {
        return Commerce.of(adapters.orderedStream().toArray(CommerceAdapter[]::new));
    }

    /**
     * Says once at start-up that Cafe24 runs on the in-memory token store. Cafe24 replaces the
     * refresh token with every refresh and revokes the old one at once, so a second instance that
     * refreshes with its own copy, or a restart that loses the pair, costs the mall its grant.
     */
    @Bean
    SmartInitializingSingleton commerceTokenStoreCheck(CommerceRuntime commerceRuntime, ObjectProvider<CommerceAdapter> adapters) {
        return () -> {
            boolean cafe24 = adapters.stream().anyMatch(adapter -> adapter.platform() == Platform.CAFE24);
            if (cafe24 && commerceRuntime.tokenStore() instanceof InMemoryTokenStore) {
                log.warn("Cafe24 is active and the tokens of its malls are kept in memory (InMemoryTokenStore). Cafe24 replaces "
                    + "the refresh token with every refresh and revokes the old one at once: with more than one application "
                    + "instance, or after a restart, a mall loses its grant and the merchant must authorize the app again. "
                    + "Define a TokenStore bean over shared storage that holds a lock per store during refreshExclusively.");
            }
        };
    }

    /** The webhook endpoint, only in a servlet application that switches it on. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    @ConditionalOnProperty(prefix = "commerce.webhook", name = "enabled", havingValue = "true")
    @EnableConfigurationProperties(WebhookProperties.class)
    static class WebhookEndpointConfiguration {

        @Bean
        @ConditionalOnMissingBean
        WebhookController commerceWebhookController(ObjectProvider<PlatformWebhookVerifier> verifiers,
                                                    ObjectProvider<WebhookHandler> handlers, WebhookProperties properties) {
            return new WebhookController(verifiers.orderedStream().toList(), handlers.orderedStream().toList(),
                properties.getMaxBodySize().toBytes());
        }
    }
}
