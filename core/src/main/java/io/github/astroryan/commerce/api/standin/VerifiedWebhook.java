package io.github.astroryan.commerce.api.standin;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.model.WebhookTopic;

import java.util.Optional;

/**
 * Stand-in for {@code io.github.astroryan.commerce.webhook.VerifiedWebhook}, with
 * {@link #unifiedTopic()}, which T1a's branch does not have and the follow-up after the merge adds.
 */
public interface VerifiedWebhook {

    Platform platform();

    StoreRef store();

    String topic();

    WebhookTopic unifiedTopic();

    String deliveryId();

    byte[] body();

    JsonNode json();

    <T> T payloadAs(Class<T> nativeType);

    Optional<byte[]> replyBody();
}
