package io.github.astroryan.commerce.api.standin;

/** Stand-in for {@code io.github.astroryan.commerce.webhook.WebhookVerifier}. */
public interface WebhookVerifier {

    /** @throws WebhookVerificationException when the request is not a genuine delivery */
    VerifiedWebhook verify(WebhookRequest request);
}
