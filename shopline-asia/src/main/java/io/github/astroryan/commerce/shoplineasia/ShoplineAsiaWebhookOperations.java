package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.WebhookSubscriptionOperations;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shoplineasia.http.ShoplineAsiaPagingLimits;
import io.github.astroryan.commerce.shoplineasia.openapi.api.WebhooksApi.CreateWebhookRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.WebhooksApi.DeleteWebhookRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.api.WebhooksApi.GetWebhooksRequest;
import io.github.astroryan.commerce.shoplineasia.openapi.model.CreateWebhookBody;
import io.github.astroryan.commerce.shoplineasia.openapi.model.Webhook;
import io.github.astroryan.commerce.shoplineasia.openapi.model.WebhookTopicsItem;
import io.github.astroryan.commerce.shoplineasia.openapi.model.WebhookStatus;
import io.github.astroryan.commerce.shoplineasia.webhook.ShoplineAsiaWebhookVerifier;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Webhook subscriptions of a SHOPLINE Asia store. A webhook of the platform is one address with a
 * list of topics. {@code subscribe} makes a webhook with one topic. {@code list} shows a webhook
 * that the native client made with several topics as one subscription per topic, all with the
 * webhook's ID, and {@code unsubscribe} deletes the webhook with all its topics.
 *
 * <p>The platform accepts a webhook only when the address already answers its verification
 * request ({@code {"topic":"webhook/verification"}}) with the reply of
 * {@code ShoplineAsiaWebhookVerifier}; otherwise {@code subscribe} fails with the platform's 422.
 *
 * Not confirmed with a live store: that Create Webhook accepts no topic outside the list of its
 * reference page, which lacks {@code product/inventory_update} and {@code application/uninstall}
 * (deliveries of both are documented); that a deleted webhook leaves the list or stays in it as
 * {@code removed} (such a webhook is not listed here).
 */
final class ShoplineAsiaWebhookOperations implements WebhookSubscriptionOperations {

    /**
     * The platform topic a unified topic subscribes to. Customers are {@code user/...} on the
     * webhooks a merchant's token makes. A unified topic without an entry cannot be subscribed to.
     */
    private static final Map<WebhookTopic, String> SUBSCRIBABLE = new EnumMap<>(Map.ofEntries(
        Map.entry(WebhookTopic.ORDER_CREATED, "order/create"),
        Map.entry(WebhookTopic.ORDER_UPDATED, "order/update"),
        Map.entry(WebhookTopic.ORDER_PAID, "order_payment/complete"),
        Map.entry(WebhookTopic.ORDER_CANCELLED, "order/cancel"),
        Map.entry(WebhookTopic.PRODUCT_CREATED, "product/create"),
        Map.entry(WebhookTopic.PRODUCT_UPDATED, "product/update"),
        Map.entry(WebhookTopic.PRODUCT_DELETED, "product/remove"),
        Map.entry(WebhookTopic.CUSTOMER_CREATED, "user/create"),
        Map.entry(WebhookTopic.CUSTOMER_UPDATED, "user/update"),
        Map.entry(WebhookTopic.CUSTOMER_DELETED, "user/remove")));

    private final ShoplineAsiaSupport support;

    ShoplineAsiaWebhookOperations(ShoplineAsiaSupport support) {
        this.support = support;
    }

    /**
     * Every webhook of the store, {@value ShoplineAsiaPagingLimits#MAX_PER_PAGE} per request. This
     * list has no {@code previous_id}: it is the one list of the adapter that pages by {@code page},
     * which the platform keeps here (it removes {@code page} from the order lists only). A page that
     * is not full is the last one, so a store with a multiple of
     * {@value ShoplineAsiaPagingLimits#MAX_PER_PAGE} webhooks costs one more request, with no items.
     */
    @Override
    public Flux<WebhookSubscription> list() {
        return support.callMany(Capability.WEBHOOK_LIST, () -> page(1)
            .expand(page -> page.webhooks().size() < ShoplineAsiaPagingLimits.MAX_PER_PAGE ? Mono.empty() : page(page.number() + 1))
            .concatMapIterable(page -> {
                List<WebhookSubscription> subscriptions = new ArrayList<>();
                List<Webhook> webhooks = page.webhooks();
                for (Webhook webhook : webhooks) {
                    if (webhook.getStatus() == WebhookStatus.REMOVED || webhook.getTopics() == null) {
                        continue;
                    }
                    for (WebhookTopicsItem topic : webhook.getTopics()) {
                        subscriptions.add(subscription(webhook, ShoplineAsiaSupport.raw(topic)));
                    }
                }
                return subscriptions;
            }));
    }

    private record WebhookPage(int number, List<Webhook> webhooks) {
    }

    private Mono<WebhookPage> page(int number) {
        return support.api.webhooks()
            .getWebhooks(GetWebhooksRequest.builder().perPage(ShoplineAsiaPagingLimits.MAX_PER_PAGE).page(number).build())
            .map(response -> new WebhookPage(number, response.getItems() == null ? List.of() : response.getItems()));
    }

    /** Not sent again after a server error: {@code list} shows whether the webhook was made. */
    @Override
    public Mono<WebhookSubscription> subscribe(WebhookTopic topic, URI address) {
        return support.call(Capability.WEBHOOK_SUBSCRIBE, () -> {
            if (topic == null || topic == WebhookTopic.UNKNOWN) {
                throw support.invalid("topic", "must be a unified topic");
            }
            if (address == null) {
                throw support.invalid("address", "is required");
            }
            String platformTopic = SUBSCRIBABLE.get(topic);
            if (platformTopic == null) {
                throw support.invalid("topic", topic + " cannot be subscribed to with the Open API (an order has no "
                    + "'fulfilled' topic; inventory and uninstall deliveries are set up for the app in the Developer Center)");
            }
            CreateWebhookBody body = CreateWebhookBody.builder().address(address.toString())
                .topics(List.of(WebhookTopicsItem.fromValue(platformTopic))).build();
            return support.api.webhooks().createWebhook(CreateWebhookRequest.builder().body(body).build())
                .map(webhook -> subscription(webhook, platformTopic));
        });
    }

    @Override
    public Mono<Void> unsubscribe(String subscriptionId) {
        return support.call(Capability.WEBHOOK_UNSUBSCRIBE, () -> support.api.webhooks()
            .deleteWebhook(DeleteWebhookRequest.builder().id(subscriptionId).build()).then());
    }

    private static WebhookSubscription subscription(Webhook webhook, String platformTopic) {
        return new WebhookSubscription(webhook.getId(), ShoplineAsiaWebhookVerifier.unifiedTopic(platformTopic),
            platformTopic, webhook.getAddress() == null ? null : URI.create(webhook.getAddress()));
    }
}
