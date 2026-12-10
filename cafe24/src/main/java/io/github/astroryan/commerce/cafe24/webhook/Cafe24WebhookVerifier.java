package io.github.astroryan.commerce.cafe24.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.Optional;

/**
 * Checks a Cafe24 webhook delivery: the header {@code X-API-Key} must be the app's webhook
 * verification key from the Developer Center, compared in constant time.
 *
 * <p><b>The key is a static shared secret and nothing signs the body.</b> A delivery that passes
 * comes from someone who knows the key; that the body is unchanged is not checked and cannot be.
 * Every delivery therefore has the assurance {@link WebhookAssurance#SHARED_KEY}, which a handler
 * for several platforms must tell from a signed body. A blank key is no key: it is refused in
 * {@code Cafe24App}, and a delivery with a blank header is refused whatever is configured.
 * Cafe24 also says deliveries can be missed: reconcile through the API (the webhook log of the
 * Admin client) where that matters.
 *
 * <p>The topic is the event number as text ({@code "90023"}), the mall is {@code resource.mall_id}
 * of the body, and the delivery ID is the header {@code X-Trace-ID}.
 */
public final class Cafe24WebhookVerifier implements WebhookVerifier {

    static final String KEY_HEADER = "X-API-Key";
    static final String DELIVERY_HEADER = "X-Trace-ID";

    /** Design section 5.9; every other event number arrives as {@link WebhookTopic#UNKNOWN}. */
    private static final Map<Integer, WebhookTopic> TOPICS = Map.ofEntries(
        Map.entry(90023, WebhookTopic.ORDER_CREATED),
        Map.entry(90024, WebhookTopic.ORDER_UPDATED),
        Map.entry(90025, WebhookTopic.ORDER_UPDATED),
        Map.entry(90064, WebhookTopic.ORDER_UPDATED),
        Map.entry(90026, WebhookTopic.ORDER_CANCELLED),
        Map.entry(90001, WebhookTopic.PRODUCT_CREATED),
        Map.entry(90002, WebhookTopic.PRODUCT_UPDATED),
        Map.entry(90003, WebhookTopic.PRODUCT_DELETED),
        Map.entry(90032, WebhookTopic.CUSTOMER_CREATED),
        Map.entry(90080, WebhookTopic.CUSTOMER_UPDATED),
        Map.entry(90147, WebhookTopic.CUSTOMER_DELETED),
        Map.entry(90075, WebhookTopic.INVENTORY_UPDATED),
        Map.entry(90077, WebhookTopic.APP_UNINSTALLED));

    private final Cafe24App app;
    private final ObjectMapper mapper;

    public Cafe24WebhookVerifier(Cafe24App app, ObjectMapper mapper) {
        this.app = app;
        this.mapper = mapper;
    }

    @Override
    public VerifiedWebhook verify(WebhookRequest request) {
        if (app.webhookKey() == null || app.webhookKey().isBlank()) {
            throw refused("The app has no webhook key configured");
        }
        String sent = request.header(KEY_HEADER);
        // A blank header is never a key, whatever is configured
        if (sent == null || sent.isBlank() || !MessageDigest.isEqual(sent.getBytes(StandardCharsets.UTF_8),
                app.webhookKey().getBytes(StandardCharsets.UTF_8))) {
            throw refused("The key of the delivery is not the app's webhook key");
        }
        // Only now is the body parsed, from one copy of the bytes that arrived
        byte[] body = request.body();
        JsonNode json;
        try {
            json = mapper.readTree(body);
        } catch (IOException e) {
            throw refused("The body of the delivery is not JSON");
        }
        String mallId = json.path("resource").path("mall_id").asText("");
        if (!json.path("event_no").canConvertToInt() || mallId.isBlank()) {
            throw refused("The delivery names no event number or no mall");
        }
        return new Delivery(StoreRef.of(Platform.CAFE24, mallId), json.get("event_no").asInt(),
            request.header(DELIVERY_HEADER), body, json);
    }

    private static WebhookVerificationException refused(String message) {
        return new WebhookVerificationException(Platform.CAFE24, message);
    }

    private final class Delivery implements VerifiedWebhook {

        private final StoreRef store;
        private final int eventNo;
        private final String deliveryId;
        private final byte[] body;
        private final JsonNode json;

        private Delivery(StoreRef store, int eventNo, String deliveryId, byte[] body, JsonNode json) {
            this.store = store;
            this.eventNo = eventNo;
            this.deliveryId = deliveryId;
            this.body = body;
            this.json = json;
        }

        @Override
        public Platform platform() {
            return Platform.CAFE24;
        }

        /** The sender knew the app's key. Nothing signs the body, the mall or the event number. */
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
            return String.valueOf(eventNo);
        }

        @Override
        public WebhookTopic unifiedTopic() {
            return TOPICS.getOrDefault(eventNo, WebhookTopic.UNKNOWN);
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
            return json.deepCopy();
        }

        @Override
        public <T> T payloadAs(Class<T> nativeType) {
            return mapper.convertValue(json, nativeType);
        }

        @Override
        public Optional<byte[]> replyBody() {
            return Optional.empty();
        }
    }
}
