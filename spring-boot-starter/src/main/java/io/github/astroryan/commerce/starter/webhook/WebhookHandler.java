package io.github.astroryan.commerce.starter.webhook;

import io.github.astroryan.commerce.webhook.VerifiedWebhook;

/**
 * Receives the deliveries that {@link WebhookController} has verified, of every active platform.
 * Every bean of this type gets every delivery, in the order of the beans, and decides by
 * {@link VerifiedWebhook#platform()} and {@link VerifiedWebhook#topic()} what to do with it. A
 * handler that throws makes the endpoint answer 500, the handlers after it are not called, and the
 * platform delivers again: de-duplicate by {@link VerifiedWebhook#deliveryId()}.
 *
 * <p>A handler runs on the request thread and the platform waits for the answer; hand long work to
 * a queue of the application.
 */
@FunctionalInterface
public interface WebhookHandler {

    void handle(VerifiedWebhook webhook);
}
