package io.github.astroryan.commerce.shoplineglobal.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobalApp;
import io.github.astroryan.commerce.shoplineglobal.auth.ShoplineGlobalSigner;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;

import java.io.IOException;
import java.util.Base64;
import java.util.Locale;
import java.util.Optional;

/**
 * Verifies a SHOPLINE global webhook: the header {@code X-Shopline-Hmac-Sha256} is the HMAC-SHA256 of the
 * raw body with the app secret. Nothing signs the headers, so the store and the topic they name are only
 * as trustworthy as the body's signature makes the sender.
 */
public final class ShoplineGlobalWebhookVerifier implements WebhookVerifier {

    static final String SIGNATURE_HEADER = "X-Shopline-Hmac-Sha256";
    static final String TOPIC_HEADER = "X-Shopline-Topic";
    static final String SHOP_DOMAIN_HEADER = "X-Shopline-Shop-Domain";
    static final String WEBHOOK_ID_HEADER = "X-Shopline-Webhook-Id";
    private static final String DOMAIN_SUFFIX = ".myshopline.com";

    private final ShoplineGlobalSigner signer;
    private final ObjectMapper mapper;

    public ShoplineGlobalWebhookVerifier(ShoplineGlobalApp app, ObjectMapper mapper) {
        this.signer = new ShoplineGlobalSigner(app.appSecret());
        this.mapper = mapper;
    }

    @Override
    public VerifiedWebhook verify(WebhookRequest request) {
        // One copy of the bytes that arrived: it is verified, kept, and never handed out itself
        byte[] body = request.body();
        String signature = request.header(SIGNATURE_HEADER);
        if (signature == null || !signatureMatches(signature.trim(), signer.hmacSha256(body))) {
            throw refused("the signature is missing or does not match the body");
        }
        String topic = request.header(TOPIC_HEADER);
        String domain = request.header(SHOP_DOMAIN_HEADER);
        if (topic == null || topic.isBlank()) {
            throw refused("the header " + TOPIC_HEADER + " is missing");
        }
        if (domain == null || !domain.endsWith(DOMAIN_SUFFIX) || domain.length() == DOMAIN_SUFFIX.length()) {
            throw refused("the header " + SHOP_DOMAIN_HEADER + " does not name a myshopline.com store: " + domain);
        }
        StoreRef store = StoreRef.of(Platform.SHOPLINE_GLOBAL, domain.substring(0, domain.length() - DOMAIN_SUFFIX.length()));
        return new Verified(mapper, store, topic, request.header(WEBHOOK_ID_HEADER), body);
    }

    /**
     * The one place that knows the encoding of the signature. The documentation's header example is
     * base64 and SHOPLINE's Go sample compares hex, so both are accepted until a delivery from a real
     * store shows which one is sent; then the other comparison is removed.
     */
    static boolean signatureMatches(String signature, byte[] mac) {
        boolean base64 = ShoplineGlobalSigner.sameText(signature, Base64.getEncoder().encodeToString(mac));
        boolean hex = ShoplineGlobalSigner.sameText(signature.toLowerCase(Locale.ROOT), ShoplineGlobalSigner.hex(mac));
        return base64 | hex;
    }

    private static WebhookVerificationException refused(String reason) {
        return new WebhookVerificationException(Platform.SHOPLINE_GLOBAL, "The webhook is refused: " + reason);
    }

    private static final class Verified implements VerifiedWebhook {

        private final ObjectMapper mapper;
        private final StoreRef store;
        private final String topic;
        private final String deliveryId;
        private final byte[] body;

        private Verified(ObjectMapper mapper, StoreRef store, String topic, String deliveryId, byte[] body) {
            this.mapper = mapper;
            this.store = store;
            this.topic = topic;
            this.deliveryId = deliveryId;
            this.body = body;
        }

        @Override
        public Platform platform() {
            return Platform.SHOPLINE_GLOBAL;
        }

        /** The HMAC covers the body; the store and the topic are headers outside it. */
        @Override
        public WebhookAssurance assurance() {
            return WebhookAssurance.SIGNED_BODY;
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
        public String deliveryId() {
            return deliveryId;
        }

        @Override
        public byte[] body() {
            return body.clone();
        }

        @Override
        public WebhookTopic unifiedTopic() {
            return ShoplineGlobalWebhookTopics.unified(topic, this::json);
        }

        @Override
        public JsonNode json() {
            try {
                return mapper.readTree(body);
            } catch (IOException e) {
                throw unreadable(e);
            }
        }

        @Override
        public <T> T payloadAs(Class<T> nativeType) {
            try {
                return mapper.readValue(body, nativeType);
            } catch (IOException e) {
                throw unreadable(e);
            }
        }

        @Override
        public Optional<byte[]> replyBody() {
            return Optional.empty();
        }

        private CommerceException unreadable(IOException e) {
            return CommerceException.builder(ErrorKind.VALIDATION, "The body of the webhook " + topic + " is not readable JSON")
                .store(store).cause(e).build();
        }
    }
}
