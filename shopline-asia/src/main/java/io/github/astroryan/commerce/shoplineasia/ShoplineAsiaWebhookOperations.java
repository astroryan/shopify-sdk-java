package io.github.astroryan.commerce.shoplineasia;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.WebhookSubscriptionOperations;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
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
     * The first {@value ShoplineAsiaPagingLimits#MAX_PER_PAGE} webhooks. The list pages by page
     * number only, which this SDK never sends; a store with more webhooks fails the call instead
     * of showing a part of them as the whole.
     */
    @Override
    public Flux<WebhookSubscription> list() {
        return support.callMany(Capability.WEBHOOK_LIST, () -> support.api.webhooks()
            .getWebhooks(GetWebhooksRequest.builder().perPage(ShoplineAsiaPagingLimits.MAX_PER_PAGE).build())
            .flatMapIterable(response -> {
                List<Webhook> webhooks = response.getItems() == null ? List.of() : response.getItems();
                if (webhooks.size() >= ShoplineAsiaPagingLimits.MAX_PER_PAGE) {
                    // Not UnsupportedCapabilityException: that one promises that nothing was sent
                    throw CommerceException.builder(ErrorKind.UNSUPPORTED, "WEBHOOK_LIST on SHOPLINE Asia: the store has "
                        + "more than " + (ShoplineAsiaPagingLimits.MAX_PER_PAGE - 1) + " webhooks, and the platform pages "
                        + "this list by page number only; list them with the native getWebhooks").store(support.store).build();
                }
                List<WebhookSubscription> subscriptions = new ArrayList<>();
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
                throw support.unsupported(Capability.WEBHOOK_SUBSCRIBE, "the topic " + topic + " cannot be subscribed to "
                    + "with the Open API (an order has no 'fulfilled' topic; inventory and uninstall deliveries are set "
                    + "up for the app in the Developer Center)");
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
