package io.github.astroryan.commerce.api.standin;

/** Stand-in for {@code io.github.astroryan.commerce.webhook.WebhookVerificationException}. */
public class WebhookVerificationException extends RuntimeException {

    public WebhookVerificationException(String message) {
        super(message);
    }
}
