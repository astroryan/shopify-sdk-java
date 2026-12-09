package io.github.astroryan.commerce.shoplineglobal.adapter;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.WebhookSubscriptionOperations;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobal;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.WebhookApi.SubscribeToAWebhookRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.api.WebhookApi.UnsubscribeFromAWebhookRequest;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.SubscribeToAWebhookBody;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.SubscribeToAWebhookBodyWebhook;
import io.github.astroryan.commerce.shoplineglobal.admin.v20260901.model.SubscribeToAWebhookResponseWebhook;
import io.github.astroryan.commerce.shoplineglobal.webhook.ShoplineGlobalWebhookTopics;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.List;

/**
 * Webhook subscriptions on Admin REST. A subscription is made for the API version of this release, which is
 * the version of the bodies SHOPLINE then delivers.
 */
final class ShoplineGlobalWebhooks implements WebhookSubscriptionOperations {

    private final ShoplineGlobalContext context;

    ShoplineGlobalWebhooks(ShoplineGlobalContext context) {
        this.context = context;
    }

    @Override
    public Flux<WebhookSubscription> list() {
        return context.flux(Capability.WEBHOOK_LIST, () -> context.api.webhook().getAListOfSubscribedWebhooks()
            .flatMapIterable(response -> response.getWebhooks() == null ? List.of() : response.getWebhooks())
            .map(ShoplineGlobalWebhooks::subscription));
    }

    /**
     * One request. {@code APP_UNINSTALLED} subscribes to SHOPLINE's one topic for installing and uninstalling
     * ({@code apps/installed_uninstalled}); the installs it also delivers arrive with the unified topic
     * {@code UNKNOWN}.
     */
    @Override
    public Mono<WebhookSubscription> subscribe(WebhookTopic topic, URI address) {
        return context.mono(Capability.WEBHOOK_SUBSCRIBE, () -> {
            String platformTopic = topic == null ? null : ShoplineGlobalWebhookTopics.platformTopic(topic);
            if (platformTopic == null) {
                throw context.invalid("topic", topic + " has no topic on SHOPLINE global; subscribe to a topic of the"
                    + " platform's own with webhook() of the native client");
            }
            if (address == null) {
                throw context.invalid("address", "is required");
            }
            SubscribeToAWebhookBody body = SubscribeToAWebhookBody.builder().webhook(SubscribeToAWebhookBodyWebhook.builder()
                .topic(platformTopic).address(address.toString()).apiVersion(ShoplineGlobal.API_VERSION).build()).build();
            return context.api.webhook().subscribeToAWebhook(SubscribeToAWebhookRequest.builder().body(body).build())
                .map(response -> subscription(response.getWebhook()));
        });
    }

    @Override
    public Mono<Void> unsubscribe(String subscriptionId) {
        return context.mono(Capability.WEBHOOK_UNSUBSCRIBE, () -> {
            Integer id;
            try {
                id = Integer.valueOf(subscriptionId);
            } catch (NumberFormatException e) {
                throw context.invalid("subscriptionId", "'" + subscriptionId + "' is not the ID of a webhook subscription of"
                    + " SHOPLINE global, which is a whole number");
            }
            return context.api.webhook().unsubscribeFromAWebhook(UnsubscribeFromAWebhookRequest.builder().id(id).build());
        });
    }

    private static WebhookSubscription subscription(SubscribeToAWebhookResponseWebhook webhook) {
        // The one topic of installs and uninstalls is what APP_UNINSTALLED subscribes to
        WebhookTopic topic = ShoplineGlobalWebhookTopics.APP_INSTALL_STATUS.equals(webhook.getTopic())
            ? WebhookTopic.APP_UNINSTALLED
            : ShoplineGlobalWebhookTopics.unified(webhook.getTopic(), () -> null);
        return new WebhookSubscription(String.valueOf(webhook.getId()), topic, webhook.getTopic(),
            webhook.getAddress() == null ? null : URI.create(webhook.getAddress()));
    }
}
