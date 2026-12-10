package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.model.WebhookTopic;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookAssurance;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Receiving a webhook: the platform's verifier accepts a genuine delivery, names its store and its
 * unified topic, and refuses a forged one. It needs no store and no {@link ContractBackend}; the
 * platform module supplies its verifier and three deliveries built from fixtures.
 */
public abstract class WebhookReceiveContract {

    protected abstract WebhookVerifier verifier();

    /** The store the deliveries below are addressed to. */
    protected abstract StoreRef store();

    /** A genuine delivery of the platform's topic for {@link WebhookTopic#ORDER_CREATED}. */
    protected abstract WebhookRequest orderCreatedDelivery();

    /** A genuine delivery of a platform topic that has no unified counterpart. */
    protected abstract WebhookRequest unmappedTopicDelivery();

    /** A delivery whose signature or key is wrong. */
    protected abstract WebhookRequest forgedDelivery();

    /**
     * What the platform's check of a genuine delivery proves: a signature over the body, or only the
     * possession of a shared key.
     */
    protected abstract WebhookAssurance assurance();

    @Test
    void aGenuineDeliverySaysHowItWasAuthenticated() {
        assertThat(verifier().verify(orderCreatedDelivery()).assurance()).isEqualTo(assurance());
        assertThat(verifier().verify(unmappedTopicDelivery()).assurance()).isEqualTo(assurance());
        // A delivery a platform verifier lets pass without a signature must say so itself
        assertThat(assurance()).isNotEqualTo(WebhookAssurance.UNSIGNED);
        // The time of an event is given only when a signature covers it, and is never null
        assertThat(verifier().verify(orderCreatedDelivery()).signedAt()).isNotNull();
        if (assurance() != WebhookAssurance.SIGNED_BODY) {
            assertThat(verifier().verify(orderCreatedDelivery()).signedAt()).isEmpty();
        }
    }

    @Test
    void aVerifiedDeliveryIsASnapshotThatAHandlerCannotChange() {
        WebhookRequest request = orderCreatedDelivery();
        byte[] arrived = request.body();
        VerifiedWebhook webhook = verifier().verify(request);
        JsonNode parsed = webhook.json();

        // What a careless handler does to the bytes it was given, and to the request's
        Arrays.fill(webhook.body(), (byte) '0');
        Arrays.fill(request.body(), (byte) '0');

        assertThat(webhook.body()).isEqualTo(arrived);
        assertThat(webhook.json()).isEqualTo(parsed);
    }

    @Test
    void aGenuineDeliveryIsVerifiedAndNamesItsStoreAndTopic() {
        WebhookRequest request = orderCreatedDelivery();

        VerifiedWebhook webhook = verifier().verify(request);

        assertThat(webhook.platform()).isEqualTo(store().platform());
        assertThat(webhook.store()).isEqualTo(store());
        assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.ORDER_CREATED);
        assertThat(webhook.topic()).isNotBlank();
        assertThat(webhook.deliveryId()).isNotBlank();
        assertThat(webhook.body()).isEqualTo(request.body());
    }

    @Test
    void aTopicWithoutUnifiedCounterpartArrivesAsUnknownWithItsRawTopic() {
        VerifiedWebhook webhook = verifier().verify(unmappedTopicDelivery());

        assertThat(webhook.unifiedTopic()).isEqualTo(WebhookTopic.UNKNOWN);
        assertThat(webhook.topic()).isNotBlank();
        assertThat(webhook.store()).isEqualTo(store());
    }

    @Test
    void aForgedDeliveryIsRefused() {
        assertThatThrownBy(() -> verifier().verify(forgedDelivery())).isInstanceOf(WebhookVerificationException.class);
    }
}
