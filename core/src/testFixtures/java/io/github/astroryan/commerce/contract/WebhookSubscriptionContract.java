package io.github.astroryan.commerce.contract;

import io.github.astroryan.commerce.api.Capability;
import io.github.astroryan.commerce.api.CommerceClient;
import io.github.astroryan.commerce.model.WebhookSubscription;
import io.github.astroryan.commerce.model.WebhookTopic;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class WebhookSubscriptionContract extends AbstractContract {

    @Test
    void subscribeThenListThenUnsubscribe() {
        String scenario = "webhook-subscribe-list-unsubscribe";
        CommerceClient client = backend().client(scenario);
        assumeWritesAllowed();
        URI address = backend().sample(URI.class);
        if (refused(client, Capability.WEBHOOK_SUBSCRIBE,
                () -> client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, address))) {
            return;
        }

        WebhookSubscription subscription = await(client.webhooks().subscribe(WebhookTopic.ORDER_CREATED, address));
        assertThat(subscription.id()).isNotBlank();
        assertThat(subscription.topic()).isEqualTo(WebhookTopic.ORDER_CREATED);
        assertThat(subscription.platformTopic()).isNotBlank();
        assertThat(subscription.address()).isEqualTo(address);

        boolean listSupported = !refused(client, Capability.WEBHOOK_LIST, () -> client.webhooks().list());
        if (listSupported) {
            assertThat(awaitAll(client.webhooks().list())).extracting(WebhookSubscription::id).contains(subscription.id());
        }
        if (!refused(client, Capability.WEBHOOK_UNSUBSCRIBE, () -> client.webhooks().unsubscribe(subscription.id()))) {
            await(client.webhooks().unsubscribe(subscription.id()));
            if (listSupported) {
                assertThat(awaitAll(client.webhooks().list())).extracting(WebhookSubscription::id)
                        .doesNotContain(subscription.id());
            }
        }
        backend().verifyRecordedRequests(scenario);
    }
}
