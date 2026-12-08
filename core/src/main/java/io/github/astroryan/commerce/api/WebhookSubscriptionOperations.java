package io.github.astroryan.commerce.api;

import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.net.URI;

public interface WebhookSubscriptionOperations {

    /** Every subscription of the app in this store, including those whose topic has no unified counterpart. */
    Flux<WebhookSubscription> list();

    /** @param topic a unified topic; {@link WebhookTopic#UNKNOWN} fails with a validation error */
    Mono<WebhookSubscription> subscribe(WebhookTopic topic, URI address);

    Mono<Void> unsubscribe(String subscriptionId);
}
