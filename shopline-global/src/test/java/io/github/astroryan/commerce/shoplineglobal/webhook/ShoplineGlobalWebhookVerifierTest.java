package io.github.astroryan.commerce.shoplineglobal.webhook;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.contract.WebhookReceiveContract;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shoplineglobal.ShoplineGlobalApp;
import io.github.astroryan.commerce.shoplineglobal.auth.ShoplineGlobalSigner;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The verifier on its own and on the contract kit's three deliveries. The two fixed signatures were
 * computed outside the SDK (Python's {@code hmac}) for the body {@link #ORDER} and the secret
 * {@code test-app-secret}.
 */
class ShoplineGlobalWebhookVerifierTest extends WebhookReceiveContract {

    private static final String SECRET = "test-app-secret";
    private static final String ORDER = "{\"id\":\"1001\",\"name\":\"sdk-contract-order\"}";
    private static final String ORDER_BASE64 = "2t037TWiDVCm84UZP4raxBbUuUuiS8FE7NO6Q/W3790=";
    private static final String ORDER_HEX = "dadd37ed35a20d50a6f385193f8adac416d4b94ba24bc144ecd3ba43f5b7efdd";
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_GLOBAL, "acme");

    private final WebhookVerifier verifier = new ShoplineGlobalWebhookVerifier(
        ShoplineGlobalApp.builder().appKey("test-app-key").appSecret(SECRET).build(), CommerceJson.mapper());

    private static WebhookRequest delivery(String topic, String body, String signature) {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        headers.put("x-shopline-topic", List.of(topic));
        headers.put("X-Shopline-Hmac-Sha256", List.of(signature));
        headers.put("X-Shopline-Shop-Domain", List.of("acme.myshopline.com"));
        headers.put("X-Shopline-Shop-Id", List.of("1610418123456"));
        headers.put("X-Shopline-API-Version", List.of("v20260901"));
        headers.put("X-Shopline-Webhook-Id", List.of("b54557e48a5fbf7d70bcd043"));
        return new WebhookRequest(body.getBytes(StandardCharsets.UTF_8), headers, Map.of());
    }

    private static String base64Signature(String body) {
        return Base64.getEncoder().encodeToString(new ShoplineGlobalSigner(SECRET).hmacSha256(body.getBytes(StandardCharsets.UTF_8)));
    }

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
        return STORE;
    }

    @Override
    protected WebhookRequest orderCreatedDelivery() {
        return delivery("orders/create", ORDER, ORDER_BASE64);
    }

    @Override
    protected WebhookRequest unmappedTopicDelivery() {
        return delivery("orders/edited", ORDER, ORDER_HEX);
    }

    @Override
    protected WebhookRequest forgedDelivery() {
        return delivery("orders/create", ORDER.replace("1001", "1002"), ORDER_BASE64);
    }

    @Test
    void theSignatureIsAcceptedInBase64AndInHex() {
        assertThat(verifier.verify(delivery("orders/create", ORDER, ORDER_BASE64)).deliveryId()).isEqualTo("b54557e48a5fbf7d70bcd043");
        assertThat(verifier.verify(delivery("orders/create", ORDER, ORDER_HEX)).topic()).isEqualTo("orders/create");
        assertThat(verifier.verify(delivery("orders/create", ORDER, ORDER_HEX.toUpperCase(Locale.ROOT))).store()).isEqualTo(STORE);
    }

    @Test
    void anAlteredBodyIsRefusedInBothEncodings() {
        String altered = ORDER + " ";

        assertThatThrownBy(() -> verifier.verify(delivery("orders/create", altered, ORDER_BASE64)))
            .isInstanceOf(WebhookVerificationException.class);
        assertThatThrownBy(() -> verifier.verify(delivery("orders/create", altered, ORDER_HEX)))
            .isInstanceOf(WebhookVerificationException.class);
        // The hex text of the right signature, encoded once more, is not a signature
        assertThatThrownBy(() -> verifier.verify(delivery("orders/create", ORDER,
            Base64.getEncoder().encodeToString(ORDER_HEX.getBytes(StandardCharsets.UTF_8)))))
            .isInstanceOf(WebhookVerificationException.class);
    }

    @Test
    void aDeliveryWithoutSignatureOrWithoutAStoreIsRefused() {
        WebhookRequest unsigned = new WebhookRequest(ORDER.getBytes(StandardCharsets.UTF_8),
            Map.of("X-Shopline-Topic", List.of("orders/create"), "X-Shopline-Shop-Domain", List.of("acme.myshopline.com")), Map.of());
        WebhookRequest otherDomain = new WebhookRequest(ORDER.getBytes(StandardCharsets.UTF_8),
            Map.of("X-Shopline-Topic", List.of("orders/create"), "X-Shopline-Hmac-Sha256", List.of(ORDER_BASE64),
                "X-Shopline-Shop-Domain", List.of("shop.example.com")), Map.of());

        assertThatThrownBy(() -> verifier.verify(unsigned)).isInstanceOf(WebhookVerificationException.class);
        assertThatThrownBy(() -> verifier.verify(otherDomain)).isInstanceOf(WebhookVerificationException.class)
            .hasMessageContaining("shop.example.com");
    }

    @Test
    void theBodyIsReadOnlyAfterVerification() {
        VerifiedWebhook webhook = verifier.verify(delivery("orders/paid", ORDER, ORDER_BASE64));

        assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.ORDER_PAID);
        assertThat(webhook.json().path("name").asText()).isEqualTo("sdk-contract-order");
        assertThat(webhook.payloadAs(Map.class).get("id")).isEqualTo("1001");
        assertThat(webhook.replyBody()).isEmpty();
    }

    @Test
    void theInstallStatusTopicIsAnUninstallOnlyWhenTheBodySaysSo() {
        String uninstall = "{\"appkey\":\"test-app-key\",\"handle\":\"acme\",\"operate\":\"UNINSTALL\"}";
        String install = "{\"appkey\":\"test-app-key\",\"handle\":\"acme\",\"operate\":\"INSTALL\"}";

        assertThat(verifier.verify(delivery("apps/installed_uninstalled", uninstall, base64Signature(uninstall))).unifiedTopic())
            .isEqualTo(WebhookTopic.APP_UNINSTALLED);
        assertThat(verifier.verify(delivery("apps/installed_uninstalled", install, base64Signature(install))).unifiedTopic())
            .isEqualTo(WebhookTopic.UNKNOWN);
    }

    @Test
    void everyUnifiedTopicHasAShoplineNameThatMapsBack() {
        for (WebhookTopic topic : WebhookTopic.values()) {
            if (topic == WebhookTopic.UNKNOWN || topic == WebhookTopic.APP_UNINSTALLED) {
                continue;
            }
            String name = ShoplineGlobalWebhookTopics.platformTopic(topic);
            assertThat(name).as(topic.name()).isNotBlank();
            assertThat(ShoplineGlobalWebhookTopics.unified(name, () -> null)).isEqualTo(topic);
        }
        assertThat(ShoplineGlobalWebhookTopics.platformTopic(WebhookTopic.ORDER_UPDATED)).isEqualTo("orders/updated");
        assertThat(ShoplineGlobalWebhookTopics.unified("orders/update", () -> null)).isEqualTo(WebhookTopic.ORDER_UPDATED);
        assertThat(ShoplineGlobalWebhookTopics.platformTopic(WebhookTopic.APP_UNINSTALLED)).isEqualTo("apps/installed_uninstalled");
        assertThat(ShoplineGlobalWebhookTopics.platformTopic(WebhookTopic.UNKNOWN)).isNull();
    }
}
