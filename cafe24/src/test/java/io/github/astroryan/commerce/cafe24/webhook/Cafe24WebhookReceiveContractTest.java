package io.github.astroryan.commerce.cafe24.webhook;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.cafe24.Cafe24App;
import io.github.astroryan.commerce.contract.WebhookReceiveContract;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.model.WebhookTopic;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * The webhook contract of the core, and what is Cafe24's own. The deliveries have the shape the
 * guide "Using webhooks" documents ({@code event_no}, {@code resource.mall_id},
 * {@code resource.event_shop_no}, headers {@code X-API-Key} and {@code X-Trace-ID}), read on
 * 2026-12-09; none was recorded from a mall.
 */
class Cafe24WebhookReceiveContractTest extends WebhookReceiveContract {

    private static final String KEY = "webhook-key-0123456789";
    private static final StoreRef MALL = StoreRef.of(Platform.CAFE24, "acmemall");

    private final Cafe24WebhookVerifier verifier =
        new Cafe24WebhookVerifier(Cafe24App.builder().clientId("app-id").clientSecret("app-secret").webhookKey(KEY).build(),
            CommerceJson.mapper());

    private static WebhookRequest delivery(String key, int eventNo) {
        String body = "{\"event_no\":" + eventNo + ",\"resource\":{\"mall_id\":\"acmemall\",\"event_shop_no\":\"1\","
            + "\"order_id\":\"20261209-0000013\",\"payment_amount\":\"30000.00\"}}";
        // Header names in lower case, as an HTTP/2 front end delivers them
        return new WebhookRequest(body.getBytes(StandardCharsets.UTF_8),
            Map.of("x-api-key", List.of(key), "x-trace-id", List.of("trace-1"), "content-type", List.of("application/json")), Map.of());
    }

    @Override
    protected WebhookVerifier verifier() {
        return verifier;
    }

    @Override
    protected StoreRef store() {
        return MALL;
    }

    /** Cafe24 authenticates the sender by a shared key and signs nothing. */
    @Override
    protected WebhookAssurance assurance() {
        return WebhookAssurance.SHARED_KEY;
    }

    @Override
    protected WebhookRequest orderCreatedDelivery() {
        return delivery(KEY, 90023);
    }

    @Override
    protected WebhookRequest unmappedTopicDelivery() {
        return delivery(KEY, 90084);
    }

    @Override
    protected WebhookRequest forgedDelivery() {
        return delivery("webhook-key-0123456780", 90023);
    }

    @Test
    void theTopicIsTheEventNumberAndTheDeliveryIdIsTheTraceId() {
        VerifiedWebhook webhook = verifier.verify(delivery(KEY, 90077));

        assertThat(webhook.topic()).isEqualTo("90077");
        assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.APP_UNINSTALLED);
        assertThat(webhook.deliveryId()).isEqualTo("trace-1");
        assertThat(webhook.json().path("resource").path("order_id").asText()).isEqualTo("20261209-0000013");
        assertThat(webhook.payloadAs(Map.class)).containsKey("resource");
        assertThat(webhook.replyBody()).isEmpty();
    }

    @Test
    void aKeyThatIsMissingShorterLongerOrDifferentIsRefused() {
        // The comparison is MessageDigest.isEqual over the whole key: no prefix or length passes
        for (String wrong : List.of("", "webhook-key", KEY + "0", KEY.toUpperCase())) {
            assertThatThrownBy(() -> verifier.verify(delivery(wrong, 90023))).isInstanceOf(WebhookVerificationException.class);
        }
        WebhookRequest noKey = new WebhookRequest("{}".getBytes(StandardCharsets.UTF_8), Map.of(), Map.of());
        assertThatThrownBy(() -> verifier.verify(noKey)).isInstanceOf(WebhookVerificationException.class);
    }

    @Test
    void theBodyIsNotParsedBeforeTheKeyIsVerified() {
        WebhookRequest garbage = new WebhookRequest("not json".getBytes(StandardCharsets.UTF_8), Map.of("X-API-Key", List.of("wrong")), Map.of());
        assertThatThrownBy(() -> verifier.verify(garbage)).hasMessageContaining("key");

        WebhookRequest keyedGarbage = new WebhookRequest("not json".getBytes(StandardCharsets.UTF_8), Map.of("X-API-Key", List.of(KEY)), Map.of());
        assertThatThrownBy(() -> verifier.verify(keyedGarbage)).isInstanceOf(WebhookVerificationException.class).hasMessageContaining("JSON");
    }

    @Test
    void anAppWithoutAWebhookKeyVerifiesNothing() {
        Cafe24WebhookVerifier keyless = new Cafe24WebhookVerifier(
            Cafe24App.builder().clientId("app-id").clientSecret("app-secret").build(), CommerceJson.mapper());

        assertThatThrownBy(() -> keyless.verify(delivery("", 90023))).isInstanceOf(WebhookVerificationException.class);
    }

    @Test
    void aBlankKeyIsRefusedWhenTheAppIsConfiguredSoThatAnEmptyHeaderCanMatchNothing() {
        // An empty configured key used to be "matched" by a delivery with an empty X-API-Key header
        for (String blank : List.of("", " ", "\t")) {
            assertThatThrownBy(() -> Cafe24App.builder().clientId("app-id").clientSecret("app-secret").webhookKey(blank).build())
                .as("webhook key '%s'", blank)
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("webhook key");
        }
    }

    @Test
    void aBlankHeaderIsRefusedWhateverIsConfigured() {
        // Blank keys the verifier is handed past the app's own check: a record made by a mapper, a subclass of a test
        Cafe24App blankKeyApp = org.mockito.Mockito.mock(Cafe24App.class);
        for (String blank : List.of("", " ")) {
            org.mockito.Mockito.when(blankKeyApp.webhookKey()).thenReturn(blank);
            Cafe24WebhookVerifier misconfigured = new Cafe24WebhookVerifier(blankKeyApp, CommerceJson.mapper());
            assertThatThrownBy(() -> misconfigured.verify(delivery(blank, 90023))).isInstanceOf(WebhookVerificationException.class);
        }
        for (String blank : List.of("", " ", "\t")) {
            assertThatThrownBy(() -> verifier.verify(delivery(blank, 90023))).isInstanceOf(WebhookVerificationException.class);
        }
    }

    @Test
    void theParsedBodyCannotBeChangedForTheNextHandler() {
        VerifiedWebhook webhook = verifier.verify(delivery(KEY, 90023));

        ((com.fasterxml.jackson.databind.node.ObjectNode) webhook.json().path("resource")).put("order_id", "changed");

        assertThat(webhook.json().path("resource").path("order_id").asText()).isEqualTo("20261209-0000013");
    }
}
