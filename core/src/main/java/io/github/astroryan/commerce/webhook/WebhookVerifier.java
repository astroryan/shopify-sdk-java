package io.github.astroryan.commerce.webhook;

/**
 * Checks that a webhook delivery comes from the platform. One implementation per platform.
 *
 * The rule for every implementation: verification works on the bytes that arrived, and nothing
 * is parsed with the SDK's mapper and no handler runs before verification has succeeded.
 */
public interface WebhookVerifier {

    /**
     * @throws io.github.astroryan.commerce.error.WebhookVerificationException when the delivery
     *         cannot be verified
     */
    VerifiedWebhook verify(WebhookRequest request);
}
