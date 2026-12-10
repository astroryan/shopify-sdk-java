package io.github.astroryan.commerce.shopify.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.contract.WebhookReceiveContract;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.shopify.MockShopify;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The contract of the core for receiving webhooks, and what review finding 2 asked for: the signature
 * is checked over the bytes that arrived, and nothing is parsed before it matches.
 */
class ShopifyWebhookReceiveContractTest extends WebhookReceiveContract {

    private static final byte[] ORDER = "{\"id\": 820982911946154508, \"email\": \"jon@example.com\"}".getBytes(StandardCharsets.UTF_8);

    private final ShopifyWebhookVerifier verifier = new ShopifyWebhookVerifier(MockShopify.CLIENT_SECRET, CommerceJson.mapper());

    @Override
    protected WebhookVerifier verifier() {
        return verifier;
    }

    @Override
    protected io.github.astroryan.commerce.webhook.WebhookAssurance assurance() {
        return io.github.astroryan.commerce.webhook.WebhookAssurance.SIGNED_BODY;
    }

    @Override
    protected StoreRef store() {
        return MockShopify.STORE;
    }

    @Override
    protected WebhookRequest orderCreatedDelivery() {
        return delivery("orders/create", ORDER, sign(ORDER));
    }

    @Override
    protected WebhookRequest unmappedTopicDelivery() {
        return delivery("themes/publish", ORDER, sign(ORDER));
    }

    @Override
    protected WebhookRequest forgedDelivery() {
        return delivery("orders/create", ORDER, sign("{}".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void theSignatureIsCheckedOverTheBytesAsTheyArrived() {
        // the same text in two encodings is two different bodies
        byte[] latin1 = "{\"note\": \"Größe\"}".getBytes(StandardCharsets.ISO_8859_1);
        byte[] utf8 = "{\"note\": \"Größe\"}".getBytes(StandardCharsets.UTF_8);

        VerifiedWebhook webhook = verifier.verify(delivery("orders/create", latin1, sign(latin1)));

        assertThat(webhook.body()).isEqualTo(latin1);
        assertThat(webhook.deliveryId()).isEqualTo("b54557e4-bdd9-4b37-8a5f-bf7d70bcd043");
        assertThatThrownBy(() -> verifier.verify(delivery("orders/create", latin1, sign(utf8)))).isInstanceOf(WebhookVerificationException.class);
        byte[] altered = ORDER.clone();
        altered[10]++;
        assertThatThrownBy(() -> verifier.verify(delivery("orders/create", altered, sign(ORDER)))).isInstanceOf(WebhookVerificationException.class);
    }

    @Test
    void aMissingOrUnreadableSignatureIsRefusedAndNothingIsParsed() {
        ObjectMapper mapper = Mockito.spy(CommerceJson.mapper());
        ShopifyWebhookVerifier spying = new ShopifyWebhookVerifier(MockShopify.CLIENT_SECRET, mapper);

        assertThatThrownBy(() -> spying.verify(delivery("orders/create", ORDER, null))).isInstanceOf(WebhookVerificationException.class);
        assertThatThrownBy(() -> spying.verify(delivery("orders/create", ORDER, "not base64 !"))).isInstanceOf(WebhookVerificationException.class);
        VerifiedWebhook verified = spying.verify(delivery("orders/create", ORDER, sign(ORDER)));

        Mockito.verifyNoInteractions(mapper);
        assertThat(verified.json().path("email").asText()).isEqualTo("jon@example.com");
    }

    @Test
    void headerNamesMayArriveInAnyCase() {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        headers.put("x-shopify-hmac-sha256", List.of(sign(ORDER)));
        headers.put("x-shopify-topic", List.of("app/uninstalled"));
        headers.put("x-shopify-shop-domain", List.of(MockShopify.STORE.storeId()));

        VerifiedWebhook webhook = verifier.verify(new WebhookRequest(ORDER, headers, Map.of()));

        assertThat(webhook.unifiedTopic()).isEqualTo(io.github.astroryan.commerce.model.WebhookTopic.APP_UNINSTALLED);
        assertThat(webhook.deliveryId()).isNull();
    }

    private static WebhookRequest delivery(String topic, byte[] body, String hmac) {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        headers.put("X-Shopify-Topic", List.of(topic));
        headers.put("X-Shopify-Shop-Domain", List.of(MockShopify.STORE.storeId()));
        headers.put("X-Shopify-API-Version", List.of("2026-10"));
        headers.put("X-Shopify-Webhook-Id", List.of("b54557e4-bdd9-4b37-8a5f-bf7d70bcd043"));
        if (hmac != null) {
            headers.put("X-Shopify-Hmac-SHA256", List.of(hmac));
        }
        return new WebhookRequest(body, headers, Map.of());
    }

    private static String sign(byte[] body) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(MockShopify.CLIENT_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(body));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
