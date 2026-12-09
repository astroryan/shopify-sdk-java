package io.github.astroryan.commerce.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.model.WebhookTopic;

import java.util.Optional;

/** A webhook delivery whose origin has been verified. */
public interface VerifiedWebhook {

    Platform platform();

    /**
     * The store the delivery belongs to. Null only for a delivery that names no store, which is a
     * subscription handshake: it has a {@link #replyBody()} and is not an event.
     */
    StoreRef store();

    /** The topic as the platform sent it: {@code orders/create}, {@code order/create}, {@code 90023}. */
    String topic();

    /** The unified topic; {@link WebhookTopic#UNKNOWN} when the platform's topic has no unified counterpart. */
    WebhookTopic unifiedTopic();

    /** The platform's ID of this delivery, for de-duplication by the application; null when it sends none. */
    String deliveryId();

    /** The body as it arrived. */
    byte[] body();

    /** The body parsed with the SDK's mapper. */
    JsonNode json();

    /** The body read into a class of the platform's native client. */
    <T> T payloadAs(Class<T> nativeType);

    /**
     * What the endpoint must answer with, when the platform expects a reply body (a subscription
     * handshake). When it is present the endpoint answers with these bytes as {@code text/plain}
     * and does not hand the delivery to event handlers; otherwise it answers with an empty 200.
     */
    Optional<byte[]> replyBody();
}
