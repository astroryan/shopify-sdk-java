package io.github.astroryan.commerce.shoplineasia.webhook;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The signature in the query string, the unsigned deliveries of staff-token subscriptions and the
 * subscription handshake. The first test is the example of
 * https://shopline-developers.readme.io/docs/webhook-signature (docs, 2026-12-09).
 */
class ShoplineAsiaWebhookVerifierTest {

    /** The secret of the documentation's example ("this secret is not for production use"). */
    static final String DOCUMENTED_SECRET = "b5138dd0a7c04f674260e1d3b3a762347421396fc5fc1bee55a2c2653c4207bd";
    private static final String DOCUMENTED_TIMESTAMP = "1618994178";
    private static final String DOCUMENTED_SIGNATURE = "ae8b68f6a26d8f95290c761d10dbce01c775fd4d734e942e643aee20c86ebf4b";
    /** The payload as the documentation prints it. */
    private static final String DOCUMENTED_PAYLOAD = """
        {
            "event": "Application",
            "merchant_id": "5dad5d2604515400018dcc90",
            "resource": {
                "_id": "607fd9c2ff790b001cd23353",
                "merchant_id": "5dad5d2604515400018dcc90",
                "updated_at": "2021-04-21T08:36:17.892Z"
            },
            "topic": "application/uninstall"
        }""";
    private static final String MERCHANT = "5dad5d2604515400018dcc90";

    private final ShoplineAsiaApp app = ShoplineAsiaApp.builder("sdk-test").clientSecret(DOCUMENTED_SECRET)
        .applicationId("6139d3970c0972001cf52180").build();
    private final ShoplineAsiaWebhookVerifier verifier = new ShoplineAsiaWebhookVerifier(app, CommerceJson.mapper());

    /** A delivery signed as SHOPLINE signs it. */
    static WebhookRequest signed(String secret, String timestamp, String body) {
        String signature = ShoplineAsiaWebhookVerifier.sign(secret, timestamp, ShoplineAsiaCanonicalJson.of(body));
        return delivery(body, timestamp, signature);
    }

    static WebhookRequest delivery(String body, String timestamp, String signature) {
        return new WebhookRequest(body.getBytes(StandardCharsets.UTF_8),
            timestamp == null ? Map.of() : Map.of("X-Shopline-Developer-Event-Timestamp", List.of(timestamp)),
            signature == null ? Map.of() : Map.of("sign", signature));
    }

    @Test
    @DisplayName("Should accept the documented example: secret, timestamp, payload and signature of the documentation")
    void acceptsTheDocumentedTestVector() {
        VerifiedWebhook webhook = verifier.verify(delivery(DOCUMENTED_PAYLOAD, DOCUMENTED_TIMESTAMP, DOCUMENTED_SIGNATURE));

        assertThat(webhook.platform()).isEqualTo(Platform.SHOPLINE_ASIA);
        assertThat(webhook.store()).isEqualTo(StoreRef.of(Platform.SHOPLINE_ASIA, MERCHANT));
        assertThat(webhook.topic()).isEqualTo("application/uninstall");
        assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.APP_UNINSTALLED);
        assertThat(webhook.json().path("resource").path("_id").asText()).isEqualTo("607fd9c2ff790b001cd23353");
        assertThat(webhook.replyBody()).isEmpty();
    }

    @Test
    @DisplayName("Should accept the same payload with other key order and whitespace, and an upper-case signature")
    void signatureDoesNotDependOnKeyOrderOrWhitespace() {
        String reordered = "{\"topic\":\"application/uninstall\",\"resource\":{\"updated_at\":\"2021-04-21T08:36:17.892Z\","
            + "\"merchant_id\":\"5dad5d2604515400018dcc90\",\"_id\":\"607fd9c2ff790b001cd23353\"},"
            + "\"merchant_id\":\"5dad5d2604515400018dcc90\",\"event\":\"Application\"}";

        assertThat(verifier.verify(delivery(reordered, DOCUMENTED_TIMESTAMP, DOCUMENTED_SIGNATURE.toUpperCase())).topic())
            .isEqualTo("application/uninstall");
    }

    @Test
    @DisplayName("Should refuse an altered body, another timestamp and another secret")
    void refusesWhatWasNotSigned() {
        String altered = DOCUMENTED_PAYLOAD.replace("application/uninstall", "application/install");
        assertThatThrownBy(() -> verifier.verify(delivery(altered, DOCUMENTED_TIMESTAMP, DOCUMENTED_SIGNATURE)))
            .isInstanceOf(WebhookVerificationException.class);
        assertThatThrownBy(() -> verifier.verify(delivery(DOCUMENTED_PAYLOAD, "1618994179", DOCUMENTED_SIGNATURE)))
            .isInstanceOf(WebhookVerificationException.class);
        assertThatThrownBy(() -> verifier.verify(signed("another-secret", DOCUMENTED_TIMESTAMP, DOCUMENTED_PAYLOAD)))
            .isInstanceOf(WebhookVerificationException.class);
        assertThatThrownBy(() -> verifier.verify(delivery(DOCUMENTED_PAYLOAD, null, DOCUMENTED_SIGNATURE)))
            .isInstanceOf(WebhookVerificationException.class).hasMessageContaining("timestamp");
    }

    // Corrected by the review of 2026-12-09: this test held that 10.0 does not carry the signature of 10.
    // The documented receiver parses the body and signs the number, for which both spellings are "10"
    @Test
    @DisplayName("Should sign a number, not its spelling: 10.0 carries the signature of 10, and 11 does not")
    void numbersAreSignedAsJavaScriptWritesThem() {
        String ten = "{\"merchant_id\":\"" + MERCHANT + "\",\"topic\":\"product/update\",\"resource\":{\"quantity\":10}}";
        // What a JavaScript signer computes for the payload: the text with the number written as 10
        String signature = ShoplineAsiaWebhookVerifier.sign(DOCUMENTED_SECRET, "1700000000",
            "{\"merchant_id\":\"" + MERCHANT + "\",\"resource\":{\"quantity\":10},\"topic\":\"product/update\"}");

        assertThat(verifier.verify(delivery(ten, "1700000000", signature)).unifiedTopic()).isEqualTo(WebhookTopic.PRODUCT_UPDATED);
        VerifiedWebhook spelledAsFraction = verifier.verify(delivery(ten.replace(":10}", ":10.0}"), "1700000000", signature));
        // The consumer reads the number that was signed
        assertThat(spelledAsFraction.json().path("resource").path("quantity").isInt()).isTrue();
        assertThat(spelledAsFraction.json().path("resource").path("quantity").asInt()).isEqualTo(10);
        assertThatThrownBy(() -> verifier.verify(delivery(ten.replace(":10}", ":11}"), "1700000000", signature)))
            .isInstanceOf(WebhookVerificationException.class);
    }

    @Test
    @DisplayName("Should refuse a signed body with a key twice: the signer and a consumer could read different values")
    void refusesADuplicateKeyEvenWhenTheSignatureOfTheLastValueMatches() {
        // Signed over the last value, as JavaScript reads it; a first-key-wins reader would see the forged token
        String body = "{\"merchant_id\":\"" + MERCHANT + "\",\"topic\":\"access_token/app_installation_token_create\","
            + "\"resource\":{\"token\":\"forged\",\"token\":\"genuine\"}}";
        String signature = ShoplineAsiaWebhookVerifier.sign(DOCUMENTED_SECRET, "1700000000",
            "{\"merchant_id\":\"" + MERCHANT + "\",\"resource\":{\"token\":\"genuine\"},"
                + "\"topic\":\"access_token/app_installation_token_create\"}");

        assertThatThrownBy(() -> verifier.verify(delivery(body, "1700000000", signature)))
            .isInstanceOf(WebhookVerificationException.class).hasMessageContaining("twice");
    }

    @Test
    @DisplayName("Should hand consumers the representation that was signed, and the bytes that arrived as a copy")
    void consumersReadTheSignedRepresentation() {
        String body = "{ \"topic\": \"order/update\", \"resource\": {\"note\": \"a \\u003c b\", \"total\": 12.50},"
            + " \"merchant_id\": \"" + MERCHANT + "\" }";
        VerifiedWebhook webhook = verifier.verify(signed(DOCUMENTED_SECRET, "1700000000", body));

        assertThat(webhook.assurance()).isEqualTo(WebhookAssurance.SIGNED_BODY);
        assertThat(webhook.json().toString()).isEqualTo("{\"merchant_id\":\"" + MERCHANT
            + "\",\"resource\":{\"note\":\"a < b\",\"total\":12.5},\"topic\":\"order/update\"}");
        assertThat(new String(webhook.body(), StandardCharsets.UTF_8)).isEqualTo(body);
        webhook.body()[0] = 'x';
        assertThat(new String(webhook.body(), StandardCharsets.UTF_8)).isEqualTo(body);
    }

    // Re-review of 2026-12-10: bytes that are not JSON could carry the signature of a valid document, and a
    // consumer of body() got bytes a strict reader rejects
    @Test
    @DisplayName("Should refuse a body that is not JSON even when the signature of what it resembles matches")
    void refusesBytesOutsideTheJsonGrammarWhateverTheirSignature() {
        String valid = "{\"merchant_id\":\"" + MERCHANT + "\",\"topic\":\"order/update\",\"resource\":{\"note\":\"line\\nbreak A\"}}";
        String signature = signed(DOCUMENTED_SECRET, "1700000000", valid).query().get("sign");
        assertThat(verifier.verify(delivery(valid, "1700000000", signature)).json().path("resource").path("note").asText())
            .isEqualTo("line\nbreak A");

        // The same text with the line break as a bare control character, and with an escape no JSON reader takes
        for (String notJson : new String[] {
            valid.replace("\\n", "\n"),
            valid.replace("A\"", "\\u+041\""),
            valid.replace("A\"", "\\u 041\""),
            valid.replace("A\"", "\\u004１\""),
            valid + "\u00A0",
            "\uFEFF" + valid}) {
            assertThatThrownBy(() -> verifier.verify(delivery(notJson, "1700000000", signature)))
                .as(notJson).isInstanceOf(WebhookVerificationException.class).hasMessageContaining("not JSON");
        }
    }

    @Test
    @DisplayName("Should give the number a JavaScript receiver reads in json() and the digits that arrived in body(), for an integer beyond 2^53")
    void anIntegerBeyondTheExactRangeIsSignedAsTheNumberItRoundsTo() {
        String body = "{\"merchant_id\":\"" + MERCHANT + "\",\"topic\":\"order/update\",\"resource\":{\"id\":9007199254740993,"
            + "\"big\":12345678901234567890123,\"quantity\":10.0}}";
        VerifiedWebhook webhook = verifier.verify(signed(DOCUMENTED_SECRET, "1700000000", body));

        // The signed value: what JSON.stringify(JSON.parse(body)) holds
        assertThat(webhook.json().path("resource").path("id").asLong()).isEqualTo(9007199254740992L);
        assertThat(webhook.json().path("resource").path("big").decimalValue()).isEqualByComparingTo("1.2345678901234568e22");
        assertThat(webhook.json().path("resource").path("quantity").isInt()).isTrue();
        // The bytes that arrived still have the digits, which the signature does not cover:
        assertThat(new String(webhook.body(), StandardCharsets.UTF_8)).contains("\"id\":9007199254740993,");
        // another integer that rounds to the same number carries the same signature, a different number does not
        String signature = signed(DOCUMENTED_SECRET, "1700000000", body).query().get("sign");
        assertThat(verifier.verify(delivery(body.replace("9007199254740993", "9007199254740992"), "1700000000", signature))
            .json().path("resource").path("id").asLong()).isEqualTo(9007199254740992L);
        assertThatThrownBy(() -> verifier.verify(delivery(body.replace("9007199254740993", "9007199254740995"), "1700000000", signature)))
            .isInstanceOf(WebhookVerificationException.class);
        // A number no JavaScript number can hold is refused, signed or not
        String overflowing = body.replace("9007199254740993", "1e400");
        // with the signature a JavaScript signer would compute: over null, which is what it makes of Infinity
        String ofNull = signed(DOCUMENTED_SECRET, "1700000000", overflowing.replace("1e400", "null")).query().get("sign");
        assertThatThrownBy(() -> verifier.verify(delivery(overflowing, "1700000000", ofNull)))
            .isInstanceOf(WebhookVerificationException.class).hasMessageContaining("beyond the range");
    }

    @Test
    @DisplayName("Should hand out the handshake reply as a copy: a caller that changes it changes nothing for the next")
    void theHandshakeReplyIsACopy() {
        VerifiedWebhook webhook = verifier.verify(delivery("{\"topic\": \"webhook/verification\"}", null, null));

        byte[] first = webhook.replyBody().orElseThrow();
        java.util.Arrays.fill(first, (byte) 'x');

        assertThat(new String(webhook.replyBody().orElseThrow(), StandardCharsets.UTF_8)).isEqualTo("NjEzOWQzOTcwYzA5NzIwMDFjZjUyMTgw");
        assertThat(webhook.replyBody().orElseThrow()).isNotSameAs(webhook.replyBody().orElseThrow());
        assertThat(webhook.signedAt()).isEmpty();
    }

    @Test
    @DisplayName("Should verify a body that carries <, > and & escaped against a signature over the literal characters")
    void escapedHtmlCharactersAreSignedLiterally() {
        String literal = "{\"merchant_id\":\"" + MERCHANT + "\",\"topic\":\"order/update\",\"resource\":{\"note\":\"a < b & c > d\"}}";
        String signature = signed(DOCUMENTED_SECRET, "1700000000", literal).query().get("sign");
        String escaped = literal.replace("<", "\\u003c").replace(">", "\\u003e").replace("&", "\\u0026");

        assertThat(verifier.verify(delivery(escaped, "1700000000", signature)).unifiedTopic()).isEqualTo(WebhookTopic.ORDER_UPDATED);
    }

    @Test
    @DisplayName("Should refuse a delivery without a signature, and a body that is not JSON")
    void refusesUnsignedDeliveries() {
        assertThatThrownBy(() -> verifier.verify(delivery(DOCUMENTED_PAYLOAD, DOCUMENTED_TIMESTAMP, null)))
            .isInstanceOf(WebhookVerificationException.class).hasMessageContaining("staff token");
        assertThatThrownBy(() -> verifier.verify(delivery("not json", DOCUMENTED_TIMESTAMP, DOCUMENTED_SIGNATURE)))
            .isInstanceOf(WebhookVerificationException.class);
    }

    @Test
    @DisplayName("Should accept an unsigned delivery only for the merchant configured as unsigned")
    void acceptsUnsignedDeliveriesOnlyWhenConfigured() {
        ShoplineAsiaWebhookVerifier staff = new ShoplineAsiaWebhookVerifier(
            ShoplineAsiaApp.builder("sdk-test").unsignedWebhookMerchantId(MERCHANT).build(), CommerceJson.mapper());
        String other = DOCUMENTED_PAYLOAD.replace("\"merchant_id\": \"5dad5d2604515400018dcc90\",\n    \"resource\"",
            "\"merchant_id\": \"000000000000000000000000\",\n    \"resource\"");

        VerifiedWebhook unsigned = staff.verify(delivery(DOCUMENTED_PAYLOAD, null, null));
        assertThat(unsigned.store().storeId()).isEqualTo(MERCHANT);
        // It says itself that nothing authenticated it; the signed delivery of the documentation says the opposite
        assertThat(unsigned.assurance()).isEqualTo(WebhookAssurance.UNSIGNED);
        assertThat(verifier.verify(delivery(DOCUMENTED_PAYLOAD, DOCUMENTED_TIMESTAMP, DOCUMENTED_SIGNATURE)).assurance())
            .isEqualTo(WebhookAssurance.SIGNED_BODY);
        assertThat(other).isNotEqualTo(DOCUMENTED_PAYLOAD);
        assertThatThrownBy(() -> staff.verify(delivery(other, null, null))).isInstanceOf(WebhookVerificationException.class);
    }

    @Test
    @DisplayName("Should answer the subscription handshake with the base64 of the application ID")
    void answersTheHandshakeWithTheApplicationId() {
        VerifiedWebhook webhook = verifier.verify(delivery("{\"topic\": \"webhook/verification\"}", null, null));

        assertThat(webhook.topic()).isEqualTo("webhook/verification");
        assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.UNKNOWN);
        // The token of the documentation's example is the base64 of this application ID
        assertThat(new String(webhook.replyBody().orElseThrow(), StandardCharsets.UTF_8)).isEqualTo("NjEzOWQzOTcwYzA5NzIwMDFjZjUyMTgw");
        assertThat(webhook.store()).isNull();
    }

    @Test
    @DisplayName("Should answer the handshake of a staff-token integration with the base64 of the merchant ID, and refuse without either ID")
    void answersTheHandshakeWithTheMerchantId() {
        ShoplineAsiaWebhookVerifier staff = new ShoplineAsiaWebhookVerifier(
            ShoplineAsiaApp.builder("sdk-test").unsignedWebhookMerchantId("6139d3970c0972001cf52180").build(), CommerceJson.mapper());
        ShoplineAsiaWebhookVerifier bare = new ShoplineAsiaWebhookVerifier(ShoplineAsiaApp.builder("sdk-test").build(), CommerceJson.mapper());
        WebhookRequest handshake = delivery("{\"topic\":\"webhook/verification\"}", null, null);

        VerifiedWebhook webhook = staff.verify(handshake);
        assertThat(new String(webhook.replyBody().orElseThrow(), StandardCharsets.UTF_8)).isEqualTo("NjEzOWQzOTcwYzA5NzIwMDFjZjUyMTgw");
        assertThat(webhook.store().storeId()).isEqualTo("6139d3970c0972001cf52180");
        assertThatThrownBy(() -> bare.verify(handshake)).isInstanceOf(WebhookVerificationException.class);
    }

    @Test
    @DisplayName("Should map the topics of design section 5.9 and leave the others UNKNOWN, with trace_id as the delivery ID")
    void mapsTopics() {
        Map<String, WebhookTopic> expected = Map.of(
            "order/create", WebhookTopic.ORDER_CREATED, "order_delivery/status_update", WebhookTopic.ORDER_UPDATED,
            "order_payment/complete", WebhookTopic.ORDER_PAID, "order/cancel", WebhookTopic.ORDER_CANCELLED,
            "product/remove", WebhookTopic.PRODUCT_DELETED, "user/create", WebhookTopic.CUSTOMER_CREATED,
            "customer/update", WebhookTopic.CUSTOMER_UPDATED, "product/inventory_update", WebhookTopic.INVENTORY_UPDATED,
            "user/sign_in", WebhookTopic.UNKNOWN, "access_token/app_installation_token_create", WebhookTopic.UNKNOWN);

        expected.forEach((topic, unified) -> {
            String body = "{\"event\":\"X\",\"merchant_id\":\"" + MERCHANT + "\",\"resource\":{},\"topic\":\"" + topic
                + "\",\"trace_id\":\"79021955-9239-4435-a6bc-62dc2a685eca\",\"ts\":\"1683038404039389949\"}";
            VerifiedWebhook webhook = verifier.verify(signed(DOCUMENTED_SECRET, "1683038404", body));
            assertThat(webhook.unifiedTopic()).as(topic).isEqualTo(unified);
            assertThat(webhook.topic()).isEqualTo(topic);
            assertThat(webhook.deliveryId()).isEqualTo("79021955-9239-4435-a6bc-62dc2a685eca");
        });
    }
}
