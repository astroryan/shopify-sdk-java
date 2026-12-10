package io.github.astroryan.commerce.webhook;

/**
 * How a webhook delivery was authenticated. The four platforms do not prove the same thing, and a
 * handler that acts on a delivery (changes data, stores a credential) must look at this first.
 */
public enum WebhookAssurance {

    /**
     * A signature over the body was checked with the app's secret: the body is what the platform
     * sent. Headers outside the signature (the topic, the store) are not covered by it.
     */
    SIGNED_BODY,

    /**
     * The delivery carried the key the platform and the app share (Cafe24's {@code x-api-key}).
     * It proves that the sender knows the key and nothing about the body: whoever has seen one
     * delivery can send another body with it.
     */
    SHARED_KEY,

    /**
     * Nothing was authenticated. The platform signs no such delivery (SHOPLINE Asia for a merchant's
     * own staff token) and the application chose to accept it. Treat the content as a hint from an
     * unknown sender: read the state from the platform's API before acting on it, and never take a
     * credential from it.
     */
    UNSIGNED
}
