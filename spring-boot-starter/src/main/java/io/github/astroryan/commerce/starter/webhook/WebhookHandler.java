package io.github.astroryan.commerce.starter.webhook;

import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;

/**
 * Receives the deliveries that {@link WebhookController} has verified, of every active platform.
 * Every bean of this type gets every authenticated delivery, in the order of the beans, and decides
 * by {@link VerifiedWebhook#platform()} and {@link VerifiedWebhook#topic()} what to do with it. A
 * handler that throws makes the endpoint answer 500, the handlers after it are not called, and the
 * platform delivers again: de-duplicate by {@link VerifiedWebhook#deliveryId()}.
 *
 * <p><b>How a delivery was authenticated differs</b>, and {@link VerifiedWebhook#assurance()} says
 * it: a signature over the body (Shopify, both SHOPLINE platforms), or only the app's shared key
 * (Cafe24, where the body is not protected). A delivery that nothing authenticated (SHOPLINE Asia
 * for a staff-token subscription, when the application switched that on) reaches only the handlers
 * that ask for it with {@link #acceptsUnsigned()}.
 *
 * <p>A handler runs on the request thread and the platform waits for the answer; hand long work to
 * a queue of the application.
 */
@FunctionalInterface
public interface WebhookHandler {

    void handle(VerifiedWebhook webhook);

    /**
     * Whether this handler also takes deliveries of assurance {@link WebhookAssurance#UNSIGNED}.
     * False unless overridden: such a delivery can be sent by anyone who knows the endpoint, so a
     * handler must be written for it. One that is treats the content as a hint, reads the state
     * from the platform's API before it acts, and takes no credential from it.
     */
    default boolean acceptsUnsigned() {
        return false;
    }
}
