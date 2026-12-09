package io.github.astroryan.commerce.model;

import java.net.URI;

/**
 * @param topic {@link WebhookTopic#UNKNOWN} when the platform topic has no unified counterpart
 * @param platformTopic the topic as the platform names it, for example {@code orders/create}
 */
public record WebhookSubscription(String id, WebhookTopic topic, String platformTopic, URI address) {

    /**
     * The record's text with the address cut down to scheme, host and path ({@link DiagnosticText}): a
     * webhook address can carry a key in its query.
     */
    @Override
    public String toString() {
        return DiagnosticText.of(this);
    }
}
