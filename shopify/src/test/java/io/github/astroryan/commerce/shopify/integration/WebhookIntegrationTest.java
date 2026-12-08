package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.webhook.WebhookSubscription;
import io.github.astroryan.commerce.shopify.model.webhook.WebhookSubscriptionFormat;
import io.github.astroryan.commerce.shopify.model.webhook.WebhookSubscriptionInput;
import io.github.astroryan.commerce.shopify.webhook.WebhookEventType;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Webhook subscriptions through {@code ShopifyApi.getWebhookSubscriptions()} against the mock
 * server, and webhook deliveries through {@code ShopifyApi.getWebhooks()}.
 */
@DisplayName("Webhook Integration Tests")
public class WebhookIntegrationTest extends BaseIntegrationTest {

    private static final String SUBSCRIPTION_ID = "gid://shopify/WebhookSubscription/892403750";
    // The value of shopify.api-secret-key in BaseIntegrationTest: Shopify signs webhooks with the app's client secret
    private static final String API_SECRET = "test-api-secret";

    private static String hmac(String body, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(body.getBytes(StandardCharsets.UTF_8)));
    }

    private Map<String, String> deliveryHeaders(String topic, String hmac) {
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Shopify-Topic", topic);
        headers.put("X-Shopify-Shop-Domain", "snowdevil.myshopify.com");
        headers.put("X-Shopify-Hmac-Sha256", hmac);
        headers.put("X-Shopify-Webhook-Id", "b54557e4-bdd9-4b37-8a5f-bf7d70bcd043");
        headers.put("X-Shopify-API-Version", API_VERSION);
        return headers;
    }

    @Test
    @DisplayName("Should read a webhook subscription with uri and apiVersion as an object")
    @SuppressWarnings("deprecation")
    void testGetWebhookSubscription() throws Exception {
        enqueueFixture("admin-graphql/webhooks/webhook-subscription.json");

        StepVerifier.create(shopifyApi.getWebhookSubscriptions().getWebhookSubscription(shop, ACCESS_TOKEN, SUBSCRIPTION_ID))
            .assertNext(subscription -> {
                assertThat(subscription.getId().getValue()).isEqualTo(SUBSCRIPTION_ID);
                assertThat(subscription.getTopic()).isEqualTo("ORDERS_CREATE");
                assertThat(subscription.getFormat()).isEqualTo(WebhookSubscriptionFormat.JSON);
                // uri is the field of 2026-10; the deprecated callbackUrl is still selected
                assertThat(subscription.getUri()).isEqualTo("https://app.example.com/webhooks/orders");
                assertThat(subscription.getCallbackUrl()).isEqualTo("https://app.example.com/webhooks/orders");
                // apiVersion is an ApiVersion object, not a string
                assertThat(subscription.getApiVersion().getHandle()).isEqualTo("2026-10");
                assertThat(subscription.getApiVersion().getDisplayName()).isEqualTo("2026-10 (Latest)");
                assertThat(subscription.getApiVersion().getSupported()).isTrue();
                assertThat(subscription.getCreatedAt()).isEqualTo(OffsetDateTime.parse("2026-11-01T10:00:00Z"));
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("webhookSubscription(id: $id)", " uri ", "apiVersion { handle displayName supported }");
        assertThat(body.path("variables").path("id").asText()).isEqualTo(SUBSCRIPTION_ID);
    }

    @Test
    @DisplayName("Should list webhook subscriptions with a cursor")
    void testGetWebhookSubscriptions() throws Exception {
        enqueueFixture("admin-graphql/webhooks/webhook-subscriptions.json");

        StepVerifier.create(shopifyApi.getWebhookSubscriptions().getWebhookSubscriptions(shop, ACCESS_TOKEN, 2, "eyJsYXN0X2lkIjo4OTI0MDM3NDl9"))
            .assertNext(connection -> {
                assertThat(connection.getEdges()).hasSize(2);
                WebhookSubscription pubSub = connection.getEdges().get(1).getNode();
                assertThat(pubSub.getTopic()).isEqualTo("RETURNS_APPROVE");
                assertThat(pubSub.getUri()).isEqualTo("pubsub://example-project:returns-topic");
                assertThat(connection.getEdges().get(1).getCursor()).isEqualTo("eyJsYXN0X2lkIjoxMDE0MTk2MzYwfQ==");
                assertThat(connection.getPageInfo().getHasNextPage()).isTrue();
                assertThat(connection.getPageInfo().getEndCursor()).isEqualTo("eyJsYXN0X2lkIjoxMDE0MTk2MzYwfQ==");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("webhookSubscriptions(first: $first, after: $after)");
        assertThat(body.path("variables").path("first").asInt()).isEqualTo(2);
        assertThat(body.path("variables").path("after").asText()).isEqualTo("eyJsYXN0X2lkIjo4OTI0MDM3NDl9");
    }

    @Test
    @DisplayName("Should create a webhook subscription and send a callbackUrl as uri")
    @SuppressWarnings("deprecation")
    void testCreateWebhookSubscriptionWithCallbackUrl() throws Exception {
        enqueueFixture("admin-graphql/webhooks/webhook-subscription-create.json");

        WebhookSubscriptionInput input = new WebhookSubscriptionInput();
        input.setCallbackUrl("https://app.example.com/webhooks/orders");
        input.setFormat(WebhookSubscriptionFormat.JSON);

        StepVerifier.create(shopifyApi.getWebhookSubscriptions().createWebhookSubscription(shop, ACCESS_TOKEN, "ORDERS_CREATE", input))
            .assertNext(subscription -> {
                assertThat(subscription.getId().getValue()).isEqualTo("gid://shopify/WebhookSubscription/1071887040");
                assertThat(subscription.getUri()).isEqualTo("https://app.example.com/webhooks/orders");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation webhookSubscriptionCreate($topic: WebhookSubscriptionTopic!, $webhookSubscription: WebhookSubscriptionInput!)",
            "webhookSubscriptionCreate(topic: $topic, webhookSubscription: $webhookSubscription)");
        assertThat(body.path("variables").path("topic").asText()).isEqualTo("ORDERS_CREATE");
        JsonNode sent = body.path("variables").path("webhookSubscription");
        // WebhookSubscriptionInput has no callbackUrl in any supported version
        assertThat(sent.path("uri").asText()).isEqualTo("https://app.example.com/webhooks/orders");
        assertThat(sent.has("callbackUrl")).isFalse();
        assertThat(sent.has("privateMetafieldNamespaces")).isFalse();
        // name exists only from 2026-04: it is sent only when set
        assertThat(sent.has("name")).isFalse();
        assertThat(sent.path("format").asText()).isEqualTo("JSON");
    }

    @Test
    @DisplayName("Should update a webhook subscription with uri, filter and name")
    void testUpdateWebhookSubscription() throws Exception {
        enqueueJson("""
            {"data":{"webhookSubscriptionUpdate":{"webhookSubscription":{"id":"gid://shopify/WebhookSubscription/892403750",
             "topic":"ORDERS_CREATE","format":"JSON","callbackUrl":"https://app.example.com/webhooks/orders-v2",
             "uri":"https://app.example.com/webhooks/orders-v2","updatedAt":"2026-12-08T09:00:00Z"},"userErrors":[]}}}
            """);

        WebhookSubscriptionInput input = new WebhookSubscriptionInput();
        input.setUri("https://app.example.com/webhooks/orders-v2");
        input.setFilter("total_price:>=100.00");
        input.setName("large-orders");

        StepVerifier.create(shopifyApi.getWebhookSubscriptions().updateWebhookSubscription(shop, ACCESS_TOKEN, SUBSCRIPTION_ID, input))
            .assertNext(subscription -> assertThat(subscription.getUri()).isEqualTo("https://app.example.com/webhooks/orders-v2"))
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("webhookSubscriptionUpdate(id: $id, webhookSubscription: $webhookSubscription)");
        assertThat(body.path("variables").path("id").asText()).isEqualTo(SUBSCRIPTION_ID);
        JsonNode sent = body.path("variables").path("webhookSubscription");
        assertThat(sent.path("uri").asText()).isEqualTo("https://app.example.com/webhooks/orders-v2");
        assertThat(sent.path("filter").asText()).isEqualTo("total_price:>=100.00");
        assertThat(sent.path("name").asText()).isEqualTo("large-orders");
        assertThat(sent.has("callbackUrl")).isFalse();
    }

    @Test
    @DisplayName("Should report userErrors of webhookSubscriptionCreate as ShopifyApiException")
    void testCreateWebhookSubscriptionUserErrors() {
        enqueueFixture("admin-graphql/webhooks/webhook-subscription-create-user-errors.json");

        WebhookSubscriptionInput input = new WebhookSubscriptionInput();
        input.setUri("https://app.example.com/webhooks/orders");

        StepVerifier.create(shopifyApi.getWebhookSubscriptions().createWebhookSubscription(shop, ACCESS_TOKEN, "ORDERS_CREATE", input))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("Address for this topic has already been taken"))
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should process a signed delivery of a topic added for 2026-10")
    void testProcessSignedWebhookDelivery() throws Exception {
        String payload = "{\"id\":945000954,\"admin_graphql_api_id\":\"gid://shopify/Return/945000954\",\"status\":\"open\",\"order\":{\"id\":450789469}}";

        StepVerifier.create(shopifyApi.getWebhooks().processWebhook(payload, deliveryHeaders("returns/approve", hmac(payload, API_SECRET))))
            .assertNext(event -> {
                assertThat(event.getTopic()).isEqualTo("returns/approve");
                assertThat(event.getEventType()).isEqualTo(WebhookEventType.RETURNS_APPROVE);
                assertThat(event.getApiVersion()).isEqualTo(API_VERSION);
                assertThat(event.getShop()).isEqualTo("snowdevil.myshopify.com");
                assertThat(event.getId()).isEqualTo("b54557e4-bdd9-4b37-8a5f-bf7d70bcd043");
                assertThat(event.getPayload().path("order").path("id").asLong()).isEqualTo(450789469L);
                assertThat(event.getVerified()).isTrue();
                assertThat(event.getProcessed()).isTrue();
            })
            .expectComplete()
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should reject a delivery whose HMAC does not match the app secret")
    void testRejectWebhookDeliveryWithWrongSignature() throws Exception {
        String payload = "{\"id\":945000954,\"status\":\"open\"}";

        StepVerifier.create(shopifyApi.getWebhooks().processWebhook(payload, deliveryHeaders("returns/approve", hmac(payload, "not-the-app-secret"))))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("signature verification failed"))
            .verify(TIMEOUT);
    }
}
