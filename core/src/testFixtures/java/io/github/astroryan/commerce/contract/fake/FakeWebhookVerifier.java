package io.github.astroryan.commerce.contract.fake;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The verifier of the fake platform: a delivery carries the app's key in the header
 * {@code X-Fake-Key}, the store in {@code X-Fake-Store}, the topic in {@code X-Fake-Topic} and the
 * delivery ID in {@code X-Fake-Delivery}.
 */
public final class FakeWebhookVerifier implements WebhookVerifier {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final Platform platform;
    private final String key;

    public FakeWebhookVerifier(Platform platform, String key) {
        this.platform = platform;
        this.key = key;
    }

    /** A delivery as the fake platform sends it. */
    public static WebhookRequest delivery(String key, String storeId, String topic, String deliveryId, String body) {
        return new WebhookRequest(body.getBytes(StandardCharsets.UTF_8), Map.of(
                "X-Fake-Key", List.of(key), "X-Fake-Store", List.of(storeId), "X-Fake-Topic", List.of(topic),
                "X-Fake-Delivery", List.of(deliveryId)), Map.of());
    }

    @Override
    public VerifiedWebhook verify(WebhookRequest request) {
        String sent = request.header("X-Fake-Key");
        if (sent == null || !MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8), key.getBytes(StandardCharsets.UTF_8))) {
            throw new WebhookVerificationException(platform, "The key of the delivery is not the app's key");
        }
        StoreRef store = StoreRef.of(platform, request.header("X-Fake-Store"));
        String topic = request.header("X-Fake-Topic");
        String deliveryId = request.header("X-Fake-Delivery");
        byte[] body = request.body();
        return new VerifiedWebhook() {
            @Override
            public Platform platform() {
                return platform;
            }

            @Override
            public WebhookAssurance assurance() {
                return WebhookAssurance.SHARED_KEY;
            }

            @Override
            public StoreRef store() {
                return store;
            }

            @Override
            public String topic() {
                return topic;
            }

            @Override
            public WebhookTopic unifiedTopic() {
                return "orders/create".equals(topic) ? WebhookTopic.ORDER_CREATED : WebhookTopic.UNKNOWN;
            }

            @Override
            public String deliveryId() {
                return deliveryId;
            }

            @Override
            public byte[] body() {
                return body.clone();
            }

            @Override
            public JsonNode json() {
                try {
                    return MAPPER.readTree(body);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }

            @Override
            public <T> T payloadAs(Class<T> nativeType) {
                return MAPPER.convertValue(json(), nativeType);
            }

            @Override
            public Optional<byte[]> replyBody() {
                return Optional.empty();
            }
        };
    }
}
