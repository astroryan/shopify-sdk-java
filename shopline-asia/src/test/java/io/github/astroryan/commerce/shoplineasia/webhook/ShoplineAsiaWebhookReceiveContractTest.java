package io.github.astroryan.commerce.shoplineasia.webhook;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.contract.WebhookReceiveContract;
import io.github.astroryan.commerce.json.CommerceJson;
import io.github.astroryan.commerce.shoplineasia.ShoplineAsiaApp;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;

/**
 * The receive contract of the unified API on SHOPLINE Asia's verifier. The deliveries have the
 * envelope of https://open-api.docs.shoplineapp.com/docs/webhook-topic-and-payload-examples
 * (docs, 2026-12-09) and are signed here with a test secret.
 */
class ShoplineAsiaWebhookReceiveContractTest extends WebhookReceiveContract {

    private static final String SECRET = "sdk-contract-secret";
    private static final StoreRef STORE = StoreRef.of(Platform.SHOPLINE_ASIA, "5e840cae77cb07003243f7c7");

    private static String envelope(String event, String topic) {
        return "{\"event\":\"" + event + "\",\"merchant_id\":\"" + STORE.storeId() + "\",\"resource\":{\"id\":\"5d3594c276e7ec003b7021c0\"},"
            + "\"topic\":\"" + topic + "\",\"trace_id\":\"79021955-9239-4435-a6bc-62dc2a685eca\",\"ts\":\"1683038404039389949\"}";
    }

    @Override
    protected WebhookVerifier verifier() {
        return new ShoplineAsiaWebhookVerifier(ShoplineAsiaApp.builder("sdk-contract").clientSecret(SECRET).build(),
            CommerceJson.mapper());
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
        return ShoplineAsiaWebhookVerifierTest.signed(SECRET, "1683038404", envelope("Order", "order/create"));
    }

    @Override
    protected WebhookRequest unmappedTopicDelivery() {
        return ShoplineAsiaWebhookVerifierTest.signed(SECRET, "1683038404", envelope("User", "user/sign_in"));
    }

    @Override
    protected WebhookRequest forgedDelivery() {
        return ShoplineAsiaWebhookVerifierTest.signed("not-the-secret", "1683038404", envelope("Order", "order/create"));
    }
}
