package io.github.astroryan.commerce.shopify.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.Map;
import java.util.Optional;

/**
 * Verifies a webhook that Shopify delivered over HTTPS: the header {@code X-Shopify-Hmac-SHA256} is
 * the base64 HMAC-SHA256 of the request body, keyed with the app's client secret. The digest is
 * computed over the bytes as they arrived, and nothing is parsed before it matches.
 */
public final class ShopifyWebhookVerifier implements WebhookVerifier {

    static final String HMAC = "X-Shopify-Hmac-SHA256";
    static final String TOPIC = "X-Shopify-Topic";
    static final String SHOP_DOMAIN = "X-Shopify-Shop-Domain";
    static final String WEBHOOK_ID = "X-Shopify-Webhook-Id";

    /** The topics of design section 5.9, as the header names them. */
    private static final Map<String, WebhookTopic> UNIFIED = Map.ofEntries(
        Map.entry("orders/create", WebhookTopic.ORDER_CREATED),
        Map.entry("orders/updated", WebhookTopic.ORDER_UPDATED),
        Map.entry("orders/paid", WebhookTopic.ORDER_PAID),
        Map.entry("orders/cancelled", WebhookTopic.ORDER_CANCELLED),
        Map.entry("orders/fulfilled", WebhookTopic.ORDER_FULFILLED),
        Map.entry("products/create", WebhookTopic.PRODUCT_CREATED),
        Map.entry("products/update", WebhookTopic.PRODUCT_UPDATED),
        Map.entry("products/delete", WebhookTopic.PRODUCT_DELETED),
        Map.entry("customers/create", WebhookTopic.CUSTOMER_CREATED),
        Map.entry("customers/update", WebhookTopic.CUSTOMER_UPDATED),
        Map.entry("customers/delete", WebhookTopic.CUSTOMER_DELETED),
        Map.entry("inventory_levels/update", WebhookTopic.INVENTORY_UPDATED),
        Map.entry("app/uninstalled", WebhookTopic.APP_UNINSTALLED));

    private final byte[] clientSecret;
    private final ObjectMapper mapper;

    public ShopifyWebhookVerifier(String clientSecret, ObjectMapper mapper) {
        this.clientSecret = clientSecret.getBytes(StandardCharsets.UTF_8);
        this.mapper = mapper;
    }

    @Override
    public VerifiedWebhook verify(WebhookRequest request) {
        String received = request.header(HMAC);
        if (received == null || !MessageDigest.isEqual(digest(request.body()), decode(received))) {
            throw new WebhookVerificationException(Platform.SHOPIFY, "The " + HMAC + " header is missing or does not match the body");
        }
        String shop = request.header(SHOP_DOMAIN);
        String topic = request.header(TOPIC);
        if (shop == null || shop.isBlank() || topic == null || topic.isBlank()) {
            throw new WebhookVerificationException(Platform.SHOPIFY, "The delivery has no " + SHOP_DOMAIN + " or no " + TOPIC + " header");
        }
        return new Verified(StoreRef.of(Platform.SHOPIFY, shop), topic, request.header(WEBHOOK_ID), request.body(), mapper);
    }

    private byte[] digest(byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(clientSecret, "HmacSHA256"));
            return mac.doFinal(body);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] decode(String base64) {
        try {
            return Base64.getDecoder().decode(base64.trim());
        } catch (IllegalArgumentException e) {
            return new byte[0];
        }
    }

    private record Verified(StoreRef store, String topic, String deliveryId, byte[] body, ObjectMapper mapper) implements VerifiedWebhook {

        @Override
        public Platform platform() {
            return Platform.SHOPIFY;
        }

        @Override
        public WebhookTopic unifiedTopic() {
            return UNIFIED.getOrDefault(topic, WebhookTopic.UNKNOWN);
        }

        @Override
        public JsonNode json() {
            try {
                return mapper.readTree(body);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public <T> T payloadAs(Class<T> nativeType) {
            try {
                return mapper.readValue(body, nativeType);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        }

        @Override
        public Optional<byte[]> replyBody() {
            return Optional.empty();
        }
    }
}
