package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.standin.StoreRef;
import io.github.astroryan.commerce.api.standin.VerifiedWebhook;
import io.github.astroryan.commerce.api.standin.WebhookRequest;
import io.github.astroryan.commerce.api.standin.WebhookVerificationException;
import io.github.astroryan.commerce.api.standin.WebhookVerifier;
import io.github.astroryan.commerce.model.WebhookTopic;
import org.junit.jupiter.api.Test;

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
