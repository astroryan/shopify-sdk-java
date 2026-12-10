package io.github.astroryan.commerce.starter.readme;

import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.auth.StoreToken;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shopify.Shopify;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsia;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.starter.webhook.WebhookHandler;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Instant;
import java.util.Map;

/** The Spring samples of README.md and of the starter's README.md; see {@link CommonSamples}. */
final class SpringSamples {

    // tag::spring-service[]
    @Service
    static class OrderSync {

        private final Commerce commerce;      // the unified API over every active platform
        private final Shopify shopify;        // the platform's own entry: native clients, auth(), webhookVerifier()

        OrderSync(Commerce commerce, Shopify shopify) {
            this.commerce = commerce;
            this.shopify = shopify;
        }

        Flux<Order> ordersSince(StoreRef store, Instant since) {
            return commerce.client(store).orders().listAll(OrderQuery.builder().createdAfter(since).build());
        }

        URI install(String shopDomain, String state) {
            return shopify.auth().authorizationUrl(StoreRef.of(Platform.SHOPIFY, shopDomain), state);
        }

        Mono<StoreToken> callback(String shopDomain, Map<String, String> queryParameters, String state) {
            return shopify.auth().complete(StoreRef.of(Platform.SHOPIFY, shopDomain), queryParameters, state);
        }
    }
    // end::spring-service[]

    // tag::spring-beans[]
    @Service
    static class Platforms {

        Platforms(Shopify shopify, ShoplineGlobal shoplineGlobal, ShoplineAsia shoplineAsia, Cafe24 cafe24) {
            // each is a bean when its module is on the classpath and its keys are set;
            // inject only the ones the application configures
        }
    }
    // end::spring-beans[]

    // tag::spring-webhook[]
    @Configuration
    static class Webhooks {

        @Bean
        WebhookHandler orders(DeliveryQueue queue) {
            return webhook -> {
                // every verified delivery of every platform arrives here, on the request thread
                if (webhook.unifiedTopic() == WebhookTopic.ORDER_CREATED && webhook.assurance() == WebhookAssurance.SIGNED_BODY) {
                    queue.add(webhook.store(), webhook.deliveryId(), webhook.body());
                }
            };
        }
    }
    // end::spring-webhook[]

    // tag::spring-token-store[]
    @Configuration
    static class Tokens {

        @Bean
        TokenStore tokenStore(MyJdbcTokenStore store) {     // replaces the in-memory store of the starter
            return store;
        }
    }
    // end::spring-token-store[]

    interface DeliveryQueue {
        void add(StoreRef store, String deliveryId, byte[] body);
    }

    interface MyJdbcTokenStore extends TokenStore {
    }
}
