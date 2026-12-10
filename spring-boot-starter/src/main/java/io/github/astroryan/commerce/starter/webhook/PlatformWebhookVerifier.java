package io.github.astroryan.commerce.starter.webhook;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.webhook.WebhookVerifier;

import java.util.Objects;

/**
 * The verifier that {@link WebhookController} uses for the deliveries of one platform. Each active
 * platform contributes one bean of this type; a {@code WebhookVerifier} alone does not say which
 * platform it is for.
 */
public record PlatformWebhookVerifier(Platform platform, WebhookVerifier verifier) {

    public PlatformWebhookVerifier {
        Objects.requireNonNull(platform, "platform");
        Objects.requireNonNull(verifier, "verifier");
    }
}
