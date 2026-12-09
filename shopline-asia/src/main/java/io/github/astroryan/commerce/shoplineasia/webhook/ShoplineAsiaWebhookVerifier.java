package io.github.astroryan.commerce.shoplineasia.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Verifies the webhooks of SHOPLINE Asia.
 *
 * <p><b>Signature.</b> A delivery carries its signature in the query string of the request URL,
 * {@code ?sign=...}, not in a header. It is the hexadecimal HMAC-SHA256, keyed with the app
 * secret, of {@code timestamp + ":" + payload}: the timestamp is the header
 * {@code x-shopline-developer-event-timestamp}, and the payload is the body with the keys of
 * every object sorted and no whitespace ({@link ShoplineAsiaCanonicalJson}). The body is not read
 * with the SDK's mapper before the signature has been checked.
 *
 * <p><b>Unsigned deliveries.</b> SHOPLINE signs only the webhooks of a Developer Center app and
 * of subscriptions made with an app token. A subscription made with a staff token is delivered
 * without {@code sign}. Such a delivery is refused, unless the app was built with
 * {@link ShoplineAsiaApp#unsignedWebhookMerchantId()}: then a delivery for that merchant is
 * accepted <strong>without any proof that SHOPLINE sent it</strong>.
 *
 * <p><b>Handshake.</b> When a subscription is created, SHOPLINE posts
 * {@code {"topic": "webhook/verification"}} to the address, unsigned, and expects the base64 of
 * the application ID (app token) or of the merchant ID (other tokens) as plain text. That delivery
 * is returned with {@link VerifiedWebhook#replyBody()} set; its {@code store()} is null for an app,
 * because the request does not say which merchant subscribes.
 *
 * <p>Not confirmed with a live store: the signature on a real delivery (only the documentation's
 * example was computed), whether staff-token webhooks are really unsigned, and the handshake.
 *
 * <p>Sources (read 2026-12-09): https://shopline-developers.readme.io/docs/webhook-signature ,
 * https://open-api.docs.shoplineapp.com/docs/webhook-verification ,
 * https://open-api.docs.shoplineapp.com/docs/webhook-topic-and-payload-examples .
 */
public final class ShoplineAsiaWebhookVerifier implements WebhookVerifier {

    static final String SIGNATURE_PARAMETER = "sign";
    static final String TIMESTAMP_HEADER = "x-shopline-developer-event-timestamp";
    static final String HANDSHAKE_TOPIC = "webhook/verification";
    private static final String HANDSHAKE_BODY = "{\"topic\":\"" + HANDSHAKE_TOPIC + "\"}";

    /**
     * The topics with a unified counterpart (design section 5.9). Customers are {@code user/...}
     * on merchant webhooks and {@code customer/...} on app webhooks.
     */
    private static final Map<String, WebhookTopic> UNIFIED_TOPICS = Map.ofEntries(
        Map.entry("order/create", WebhookTopic.ORDER_CREATED),
        Map.entry("order/update", WebhookTopic.ORDER_UPDATED),
        Map.entry("order_delivery/status_update", WebhookTopic.ORDER_UPDATED),
        Map.entry("order_payment/complete", WebhookTopic.ORDER_PAID),
        Map.entry("order/cancel", WebhookTopic.ORDER_CANCELLED),
        Map.entry("product/create", WebhookTopic.PRODUCT_CREATED),
        Map.entry("product/update", WebhookTopic.PRODUCT_UPDATED),
        Map.entry("product/remove", WebhookTopic.PRODUCT_DELETED),
        Map.entry("user/create", WebhookTopic.CUSTOMER_CREATED),
        Map.entry("user/update", WebhookTopic.CUSTOMER_UPDATED),
        Map.entry("user/remove", WebhookTopic.CUSTOMER_DELETED),
        Map.entry("customer/create", WebhookTopic.CUSTOMER_CREATED),
        Map.entry("customer/update", WebhookTopic.CUSTOMER_UPDATED),
        Map.entry("customer/remove", WebhookTopic.CUSTOMER_DELETED),
        Map.entry("product/inventory_update", WebhookTopic.INVENTORY_UPDATED),
        Map.entry("application/uninstall", WebhookTopic.APP_UNINSTALLED));

    private final ShoplineAsiaApp app;
    private final ObjectMapper mapper;

    public ShoplineAsiaWebhookVerifier(ShoplineAsiaApp app, ObjectMapper mapper) {
        this.app = app;
        this.mapper = mapper;
    }

    @Override
    public VerifiedWebhook verify(WebhookRequest request) {
        String canonical;
        try {
            String text = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(request.body())).toString();
            canonical = ShoplineAsiaCanonicalJson.of(text);
        } catch (CharacterCodingException | IllegalArgumentException e) {
            throw refused("The body of the delivery is not JSON in UTF-8");
        }
        if (canonical.equals(HANDSHAKE_BODY)) {
            return handshake(request.body());
        }

        String signature = request.query().get(SIGNATURE_PARAMETER);
        boolean signed = signature != null && !signature.isBlank();
        if (signed) {
            checkSignature(signature, request.header(TIMESTAMP_HEADER), canonical);
        } else if (app.unsignedWebhookMerchantId() == null) {
            throw refused("The delivery has no '" + SIGNATURE_PARAMETER + "' query parameter. Webhooks of a subscription "
                + "made with a staff token are not signed; see ShoplineAsiaApp.unsignedWebhookMerchantId");
        }

        JsonNode json = parse(request.body());
        String merchantId = json.path("merchant_id").asText("");
        if (merchantId.isEmpty()) {
            throw refused("The delivery names no merchant_id");
        }
        if (!signed && !merchantId.equals(app.unsignedWebhookMerchantId())) {
            throw refused("An unsigned delivery is accepted only for the configured merchant");
        }
        String topic = json.path("topic").asText("");
        return new Delivery(StoreRef.of(Platform.SHOPLINE_ASIA, merchantId), topic,
            unifiedTopic(topic), json.path("trace_id").asText(null),
            request.body(), null);
    }

    /** The unified topic of a platform topic; {@code UNKNOWN} for one without a unified counterpart. */
    public static WebhookTopic unifiedTopic(String platformTopic) {
        return platformTopic == null ? WebhookTopic.UNKNOWN : UNIFIED_TOPICS.getOrDefault(platformTopic, WebhookTopic.UNKNOWN);
    }

    private VerifiedWebhook handshake(byte[] body) {
        String id = app.applicationId() != null ? app.applicationId() : app.unsignedWebhookMerchantId();
        if (id == null) {
            throw refused("The subscription handshake needs ShoplineAsiaApp.applicationId (or the merchant ID of an "
                + "integration by staff token)");
        }
        StoreRef store = app.applicationId() == null ? StoreRef.of(Platform.SHOPLINE_ASIA, id) : null;
        byte[] reply = Base64.getEncoder().encode(id.getBytes(StandardCharsets.UTF_8));
        return new Delivery(store, HANDSHAKE_TOPIC, WebhookTopic.UNKNOWN, null, body, reply);
    }

    private void checkSignature(String signature, String timestamp, String canonical) {
        if (app.clientSecret() == null || app.clientSecret().isBlank()) {
            throw refused("ShoplineAsiaApp.clientSecret is needed to check a webhook signature");
        }
        if (timestamp == null || timestamp.isBlank()) {
            throw refused("The delivery has no " + TIMESTAMP_HEADER + " header");
        }
        String expected = sign(app.clientSecret(), timestamp, canonical);
        if (!MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8),
            signature.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
            throw refused("The signature of the delivery does not match its body");
        }
    }

    /** The hexadecimal HMAC-SHA256 of {@code timestamp + ":" + canonical}, keyed with the app secret. */
    static String sign(String secret, String timestamp, String canonical) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((timestamp + ":" + canonical).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private JsonNode parse(byte[] body) {
        try {
            return mapper.readTree(body);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static WebhookVerificationException refused(String message) {
        return new WebhookVerificationException(Platform.SHOPLINE_ASIA, message);
    }

    private final class Delivery implements VerifiedWebhook {

        private final StoreRef store;
        private final String topic;
        private final WebhookTopic unifiedTopic;
        private final String deliveryId;
        private final byte[] body;
        private final byte[] reply;

        private Delivery(StoreRef store, String topic, WebhookTopic unifiedTopic, String deliveryId, byte[] body, byte[] reply) {
            this.store = store;
            this.topic = topic;
            this.unifiedTopic = unifiedTopic;
            this.deliveryId = deliveryId;
            this.body = body;
            this.reply = reply;
        }

        @Override
        public Platform platform() {
            return Platform.SHOPLINE_ASIA;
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
            return unifiedTopic;
        }

        /** {@code trace_id} of the body: the same for every resend of one event. */
        @Override
        public String deliveryId() {
            return deliveryId;
        }

        @Override
        public byte[] body() {
            return body;
        }

        @Override
        public JsonNode json() {
            return parse(body);
        }

        /** The whole envelope ({@code event}, {@code merchant_id}, {@code resource}, {@code topic} …) read into the type. */
        @Override
        public <T> T payloadAs(Class<T> nativeType) {
            return mapper.convertValue(json(), nativeType);
        }

        @Override
        public Optional<byte[]> replyBody() {
            return Optional.ofNullable(reply);
        }
    }
}
