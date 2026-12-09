package io.github.astroryan.commerce.shopify;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.StoreOperations;
import io.github.astroryan.commerce.api.WebhookSubscriptionOperations;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.model.StoreInfo;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminMutations;
import io.github.astroryan.commerce.shopify.admin.v2026_10.AdminQueries;
import io.github.astroryan.commerce.shopify.admin.v2026_10.ShopLocale;
import io.github.astroryan.commerce.shopify.admin.v2026_10.WebhookSubscriptionFormat;
import io.github.astroryan.commerce.shopify.admin.v2026_10.WebhookSubscriptionInput;
import io.github.astroryan.commerce.shopify.admin.v2026_10.WebhookSubscriptionTopic;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.Map;

/**
 * The facts of the store and its webhook subscriptions.
 *
 * <p>{@code storeInfo().get()} is two requests: the shop, and the shop's locales for the primary one,
 * which the shop object does not have.
 *
 * <p>A subscription is made for JSON deliveries over HTTPS. Its {@code platformTopic} is the name of
 * the topic in the Admin API ({@code ORDERS_CREATE}); a delivery names the same topic as
 * {@code orders/create} in its header, which {@code ShopifyWebhookVerifier} maps to the unified topic.
 * Shopify refuses a second subscription of the same topic and address, so a repeated
 * {@code subscribe} after an unknown outcome fails with a validation error when the first one was processed.
 */
final class ShopifyStoreOperations implements StoreOperations, WebhookSubscriptionOperations {

    /** The unified topics of design section 5.9 as the Admin API names them. */
    private static final Map<WebhookTopic, WebhookSubscriptionTopic> TOPICS = new EnumMap<>(Map.ofEntries(
        Map.entry(WebhookTopic.ORDER_CREATED, WebhookSubscriptionTopic.ORDERS_CREATE),
        Map.entry(WebhookTopic.ORDER_UPDATED, WebhookSubscriptionTopic.ORDERS_UPDATED),
        Map.entry(WebhookTopic.ORDER_PAID, WebhookSubscriptionTopic.ORDERS_PAID),
        Map.entry(WebhookTopic.ORDER_CANCELLED, WebhookSubscriptionTopic.ORDERS_CANCELLED),
        Map.entry(WebhookTopic.ORDER_FULFILLED, WebhookSubscriptionTopic.ORDERS_FULFILLED),
        Map.entry(WebhookTopic.PRODUCT_CREATED, WebhookSubscriptionTopic.PRODUCTS_CREATE),
        Map.entry(WebhookTopic.PRODUCT_UPDATED, WebhookSubscriptionTopic.PRODUCTS_UPDATE),
        Map.entry(WebhookTopic.PRODUCT_DELETED, WebhookSubscriptionTopic.PRODUCTS_DELETE),
        Map.entry(WebhookTopic.CUSTOMER_CREATED, WebhookSubscriptionTopic.CUSTOMERS_CREATE),
        Map.entry(WebhookTopic.CUSTOMER_UPDATED, WebhookSubscriptionTopic.CUSTOMERS_UPDATE),
        Map.entry(WebhookTopic.CUSTOMER_DELETED, WebhookSubscriptionTopic.CUSTOMERS_DELETE),
        Map.entry(WebhookTopic.INVENTORY_UPDATED, WebhookSubscriptionTopic.INVENTORY_LEVELS_UPDATE),
        Map.entry(WebhookTopic.APP_UNINSTALLED, WebhookSubscriptionTopic.APP_UNINSTALLED)));

    private final ShopifyCommerceClient client;

    ShopifyStoreOperations(ShopifyCommerceClient client) {
        this.client = client;
    }

    @Override
    public Mono<StoreInfo> get() {
        return client.call(Capability.STORE_GET, () -> client.required(client.execute(AdminQueries.shop()
                .select(shop -> shop.name().currencyCode().ianaTimezone().myshopifyDomain().primaryDomain(domain -> domain.host()))),
                "shop")
            .flatMap(shop -> client.execute(AdminQueries.shopLocales().select(locale -> locale.locale().primary()))
                .map(locales -> new StoreInfo(shop.name(),
                    shop.primaryDomain() != null ? shop.primaryDomain().host() : shop.myshopifyDomain(),
                    shop.currencyCode() != null ? shop.currencyCode().name() : null, zone(shop.ianaTimezone()),
                    locales.stream().filter(locale -> Boolean.TRUE.equals(locale.primary())).map(ShopLocale::locale)
                        .findFirst().orElse(null)))));
    }

    private ZoneId zone(String ianaTimezone) {
        try {
            return ianaTimezone == null ? null : ZoneId.of(ianaTimezone);
        } catch (DateTimeException e) {
            throw CommerceException.builder(ErrorKind.SERVER, "Shopify named a time zone this JVM does not know: " + ianaTimezone)
                .store(client.store()).cause(e).build();
        }
    }

    @Override
    public Flux<WebhookSubscription> list() {
        return client.callMany(Capability.WEBHOOK_LIST, () -> client.all(AdminQueries.webhookSubscriptions()
                .select(subscription -> subscription.id().topic().uri()))
            .map(ShopifyStoreOperations::subscription));
    }

    @Override
    public Mono<WebhookSubscription> subscribe(WebhookTopic topic, URI address) {
        return client.call(Capability.WEBHOOK_SUBSCRIBE, () -> {
            if (topic == null || !TOPICS.containsKey(topic)) {
                throw client.invalid("topic", "must be a unified topic; any other Shopify topic is subscribed with ShopifyAdminClient");
            }
            if (address == null) {
                throw client.invalid("address", "is required");
            }
            return client.execute(AdminMutations.webhookSubscriptionCreate(TOPICS.get(topic),
                        WebhookSubscriptionInput.builder().uri(address.toString()).format(WebhookSubscriptionFormat.JSON).build())
                    .select(payload -> payload.webhookSubscription(subscription -> subscription.id().topic().uri())))
                .flatMap(payload -> Mono.justOrEmpty(payload.webhookSubscription()))
                .map(ShopifyStoreOperations::subscription);
        });
    }

    @Override
    public Mono<Void> unsubscribe(String subscriptionId) {
        return client.call(Capability.WEBHOOK_UNSUBSCRIBE, () -> client.execute(
                AdminMutations.webhookSubscriptionDelete(subscriptionId)
                    .select(payload -> payload.deletedWebhookSubscriptionId()))
            .then());
    }

    private static WebhookSubscription subscription(io.github.astroryan.commerce.shopify.admin.v2026_10.WebhookSubscription source) {
        WebhookTopic unified = TOPICS.entrySet().stream().filter(entry -> entry.getValue() == source.topic())
            .map(Map.Entry::getKey).findFirst().orElse(WebhookTopic.UNKNOWN);
        return new WebhookSubscription(source.id(), unified, source.topic() != null ? source.topic().name() : null,
            source.uri() != null ? URI.create(source.uri()) : null);
    }
}
