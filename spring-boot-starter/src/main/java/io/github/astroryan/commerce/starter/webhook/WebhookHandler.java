package io.github.astroryan.commerce.starter.webhook;

import io.github.astroryan.commerce.webhook.VerifiedWebhook;

/**
 * Receives the deliveries that {@link WebhookController} has verified. Every bean of this type gets
 * every delivery and decides by {@link VerifiedWebhook#topic()} what to do with it. A handler that
 * throws makes the endpoint answer 500, and the platform delivers again.
 */
@FunctionalInterface
public interface WebhookHandler {

    void handle(VerifiedWebhook webhook);
}
