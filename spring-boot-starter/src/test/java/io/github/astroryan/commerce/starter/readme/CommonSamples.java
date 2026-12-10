package io.github.astroryan.commerce.starter.readme;

import io.github.astroryan.commerce.Commerce;
import io.github.astroryan.commerce.CommerceRuntime;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CapabilitySupport;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.auth.InMemoryTokenStore;
import io.github.astroryan.commerce.auth.TokenStore;
import io.github.astroryan.commerce.cafe24.Cafe24;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.RateLimitedException;
import io.github.astroryan.commerce.error.ValidationException;
import io.github.astroryan.commerce.model.CancelOrder;
import io.github.astroryan.commerce.model.Order;
import io.github.astroryan.commerce.model.OrderQuery;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.paging.Page;
import io.github.astroryan.commerce.shopify.Shopify;
import io.github.astroryan.commerce.shopify.ShopifyApp;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;

/**
 * The samples of README.md and MIGRATION.md that belong to no single platform. The text between a
 * {@code tag::name[]} and an {@code end::name[]} comment is a code block of those files;
 * {@link DocumentationSamplesTest} fails when a block of the documents is not one of these.
 */
final class CommonSamples {

    void wiring() {
        // tag::wiring[]
        CommerceRuntime runtime = CommerceRuntime.builder()
                .tokenStore(new InMemoryTokenStore())      // development only: see "Tokens"
                .build();                                  // one per application: HTTP client, JSON mapper, token store

        Shopify shopify = Shopify.create(ShopifyApp.builder()
                .clientId(System.getenv("SHOPIFY_CLIENT_ID"))
                .clientSecret(System.getenv("SHOPIFY_CLIENT_SECRET"))
                .build(), runtime);
        Cafe24 cafe24 = Cafe24.create(Cafe24App.builder()
                .clientId(System.getenv("CAFE24_CLIENT_ID"))
                .clientSecret(System.getenv("CAFE24_CLIENT_SECRET"))
                .build(), runtime);

        // the unified API over every platform the application uses
        Commerce commerce = Commerce.of(shopify.adapter(), cafe24.adapter());
        CommerceClient client = commerce.client(StoreRef.of(Platform.CAFE24, "acmemall"));
        // end::wiring[]
        client.store();
    }

    // tag::unified-orders[]
    /** The same code for a store of any platform. */
    Flux<Order> ordersSince(CommerceClient client, Instant since) {
        return client.orders().listAll(OrderQuery.builder().createdAfter(since).pageSize(50).build());
    }

    /** One page at a time: the cursor of a page is the platform's own continuation value. */
    Mono<Page<Order>> nextPage(CommerceClient client, OrderQuery query, Page<Order> page) {
        return client.orders().list(query.withCursor(page.nextCursor()));
    }
    // end::unified-orders[]

    void capabilities(CommerceClient client) {
        // tag::capabilities[]
        if (client.capabilities().supports(Capability.WEBHOOK_SUBSCRIBE)) {
            client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, URI.create("https://app.example/webhooks/shopify")).block();
        }
        CapabilitySupport create = client.capabilities().describe(Capability.PRODUCT_CREATE);
        create.note();                 // the limit, in words; null for an operation without one
        create.requiredExtension();    // Cafe24: Optional[Cafe24Product.class]
        // end::capabilities[]
    }

    // tag::errors[]
    Order cancel(CommerceClient client, String orderId) {
        try {
            return client.orders().cancel(orderId, CancelOrder.builder().reason("customer").build()).block();
        } catch (ValidationException e) {
            // a field the platform does not take, or refuses: nothing to send again as it is
            throw new IllegalArgumentException("Rejected: " + e.fieldErrors(), e);
        } catch (RateLimitedException e) {
            // the SDK already waited and sent again; the platform asks for a longer wait than it takes itself
            Duration wait = e.retryAfter();
            throw new IllegalStateException("Try again in " + wait, e);
        } catch (CommerceException e) {
            if (e.kind() == ErrorKind.TRANSPORT || e.kind() == ErrorKind.SERVER) {
                // unknown outcome: the cancellation may have arrived. Read the order before sending it again
                return client.orders().get(orderId).block();
            }
            throw e;
        }
    }
    // end::errors[]

    // tag::token-store[]
    CommerceRuntime runtime(TokenStore sharedStore) {     // your implementation over a database all instances share
        return CommerceRuntime.builder().tokenStore(sharedStore).build();
    }
    // end::token-store[]
}
