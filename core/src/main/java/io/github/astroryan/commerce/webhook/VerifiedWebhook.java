package io.github.astroryan.commerce.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.model.WebhookTopic;

import java.time.Instant;
import java.util.Optional;

/**
 * A webhook delivery that the platform's verifier accepted. What "accepted" proves differs:
 * {@link #assurance()} says it, and it is not always a signature.
 */
public interface VerifiedWebhook {

    Platform platform();

    /**
     * How this delivery was authenticated. Only {@link WebhookAssurance#SIGNED_BODY} proves that the
     * body comes from the platform; a handler for every platform checks this before it acts.
     */
    WebhookAssurance assurance();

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

    /**
     * The time the platform dated the event with, <b>when the signature covers it</b>: a time nobody
     * but the platform can have set, by which events that arrive out of order or twice can be put in
     * order. Empty when the platform signs no time (Shopify, SHOPLINE global and Cafe24 sign the body
     * only; a time in one of their headers proves nothing), and for a delivery that is not signed.
     */
    default Optional<Instant> signedAt() {
        return Optional.empty();
    }

    /**
     * The bytes of the body as they arrived: a new copy with every call, so a handler that changes
     * the array changes nothing for the next one.
     *
     * <p>On Shopify and SHOPLINE global the signature is over these bytes, so every byte is the
     * platform's. <b>On SHOPLINE Asia it is not:</b> the signature is over a canonical text made from
     * the JSON, and different bytes can have the same canonical text (white space, the order of
     * keys, the spelling of a number or an escape). The bytes are valid JSON in UTF-8 with no key
     * twice, but which of those spellings arrived is not authenticated: take values from
     * {@link #json()}, and keep these bytes for a record of what arrived only.
     */
    byte[] body();

    /**
     * The body parsed with the SDK's mapper, a new tree with every call. Where the platform signs a
     * representation of the JSON rather than the bytes (SHOPLINE Asia), this is the representation
     * that was signed, and so the value the signature vouches for; a body it cannot be read from
     * without doubt (a duplicate key, text that is not JSON, a number beyond a JavaScript number)
     * is refused.
     *
     * <p>On SHOPLINE Asia a number is the number a JavaScript receiver reads (binary64). An integer
     * beyond 2^53 therefore reads here as the nearest such number ({@code 9007199254740993} as
     * {@code 9007199254740992}) while {@link #body()} still has the digits that arrived. Those last
     * digits are not covered by the signature: any integer that rounds to the same number carries
     * the same signature. An ID that large is only safe as a JSON string.
     */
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
