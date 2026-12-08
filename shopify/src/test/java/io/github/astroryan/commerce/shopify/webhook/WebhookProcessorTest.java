package io.github.astroryan.commerce.shopify.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.auth.ShopifyOAuth;
import io.github.astroryan.commerce.shopify.client.HttpClientService;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebhookProcessorTest {

    private static final String API_SECRET = "test-api-secret";

    // Not used to verify webhooks
    @Mock
    private HttpClientService httpClientService;

    private ObjectMapper objectMapper;
    private List<WebhookHandler> handlers;
    private WebhookProcessor webhookProcessor;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        handlers = new ArrayList<>();
        // The real context and HMAC check: no webhook secret, so deliveries are verified with the API secret key
        webhookProcessor = processorFor(ShopifyAuthContext.builder()
            .apiKey("test-api-key")
            .apiSecretKey(API_SECRET)
            .hostName("test-app.example.com")
            .build());
    }

    private WebhookProcessor processorFor(ShopifyAuthContext context) {
        return new WebhookProcessor(context, new ShopifyOAuth(context, httpClientService, objectMapper), objectMapper, handlers);
    }

    // The signature Shopify sends: Base64 of the HMAC-SHA256 of the raw body
    private static String sign(String payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sign(String payload) {
        return sign(payload, API_SECRET);
    }

    private static Map<String, String> delivery(String hmac) {
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Shopify-Topic", "orders/create");
        headers.put("X-Shopify-Shop-Domain", "test-shop.myshopify.com");
        if (hmac != null) {
            headers.put("X-Shopify-Hmac-Sha256", hmac);
        }
        return headers;
    }

    @Test
    @DisplayName("Should accept a delivery signed with the API secret key when no webhook secret is set")
    void testAcceptsDeliverySignedWithApiSecret() {
        String payload = "{\"id\":1}";

        StepVerifier.create(webhookProcessor.processWebhook(payload, delivery(sign(payload, API_SECRET))))
            .assertNext(event -> {
                assertThat(event.getVerified()).isTrue();
                assertThat(event.getProcessed()).isTrue();
            })
            .verifyComplete();
        assertThat(webhookProcessor.verifyWebhookSignature(payload, sign(payload, API_SECRET))).isTrue();
        assertThat(webhookProcessor.verifyWebhookSignature(payload, "sha256=" + sign(payload, API_SECRET))).isTrue();
    }

    @Test
    @DisplayName("Should reject a delivery signed with another key")
    void testRejectsDeliverySignedWithAnotherKey() {
        String payload = "{\"id\":1}";
        AtomicReference<WebhookEvent> handled = new AtomicReference<>();
        handlers.add(new TestWebhookHandler("*", event -> {
            handled.set(event);
            return Mono.empty();
        }));

        StepVerifier.create(webhookProcessor.processWebhook(payload, delivery(sign(payload, "another-key"))))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("signature verification failed"))
            .verify();

        // A rejected delivery reaches no handler
        assertThat(handled.get()).isNull();
        assertThat(webhookProcessor.getStats().getTotalFailed()).isEqualTo(1);
        // A signature of the right key for another body does not pass either
        assertThat(webhookProcessor.verifyWebhookSignature(payload, sign("{\"id\":2}", API_SECRET))).isFalse();
    }

    @Test
    @DisplayName("Should accept only the webhook secret when one is set")
    void testWebhookSecretReplacesApiSecret() {
        String payload = "{\"id\":1}";
        WebhookProcessor processor = processorFor(ShopifyAuthContext.builder()
            .apiKey("test-api-key")
            .apiSecretKey(API_SECRET)
            .webhookSecret("secret-of-an-admin-webhook")
            .hostName("test-app.example.com")
            .build());

        StepVerifier.create(processor.processWebhook(payload, delivery(sign(payload, "secret-of-an-admin-webhook"))))
            .assertNext(event -> assertThat(event.getVerified()).isTrue())
            .verifyComplete();
        // The API secret key is no longer accepted
        StepVerifier.create(processor.processWebhook(payload, delivery(sign(payload, API_SECRET))))
            .expectError(ShopifyApiException.class)
            .verify();
    }

    @Test
    @DisplayName("Should reject every delivery when no secret is configured at all")
    void testRejectsWhenNoSecretIsConfigured() {
        String payload = "{\"id\":1}";
        WebhookProcessor processor = processorFor(ShopifyAuthContext.builder()
            .apiKey("test-api-key")
            .hostName("test-app.example.com")
            .build());

        // Not even a signature made with an empty key is accepted
        for (String hmac : new String[] {sign(payload, API_SECRET), sign(payload, " "), "", null}) {
            StepVerifier.create(processor.processWebhook(payload, delivery(hmac)))
                .expectError(ShopifyApiException.class)
                .verify();
        }
        assertThat(processor.verifyWebhookSignature(payload, sign(payload, API_SECRET))).isFalse();
    }

    @Test
    @DisplayName("Should verify the deprecated processWebhookWithoutVerification too")
    @SuppressWarnings("deprecation")
    void testProcessWebhookWithoutVerificationVerifies() {
        String payload = "{\"id\":1}";

        StepVerifier.create(webhookProcessor.processWebhookWithoutVerification(payload, delivery(sign(payload, "another-key"))))
            .expectError(ShopifyApiException.class)
            .verify();
        StepVerifier.create(webhookProcessor.processWebhookWithoutVerification(payload, delivery(sign(payload))))
            .assertNext(event -> assertThat(event.getVerified()).isTrue())
            .verifyComplete();
    }

    @Test
    @DisplayName("Should find Shopify's headers whatever their case")
    void testHeaderNamesAreCaseInsensitive() {
        String payload = "{\"id\":1}";
        // Shopify documents X-Shopify-Hmac-SHA256; HTTP/2 delivers header names in lower case
        Map<String, String> asDocumented = Map.of(
            "X-Shopify-Topic", "orders/create",
            "X-Shopify-Hmac-SHA256", sign(payload),
            "X-Shopify-Shop-Domain", "test-shop.myshopify.com");
        Map<String, String> lowerCase = Map.of(
            "x-shopify-topic", "orders/create",
            "x-shopify-hmac-sha256", sign(payload),
            "x-shopify-shop-domain", "test-shop.myshopify.com",
            "x-shopify-api-version", "2026-10",
            "x-shopify-webhook-id", "webhook-123");

        StepVerifier.create(webhookProcessor.processWebhook(payload, asDocumented))
            .assertNext(event -> assertThat(event.getVerified()).isTrue())
            .verifyComplete();
        StepVerifier.create(webhookProcessor.processWebhook(payload, lowerCase))
            .assertNext(event -> {
                assertThat(event.getVerified()).isTrue();
                assertThat(event.getTopic()).isEqualTo("orders/create");
                assertThat(event.getEventType()).isEqualTo(WebhookEventType.ORDERS_CREATE);
                assertThat(event.getShop()).isEqualTo("test-shop.myshopify.com");
                assertThat(event.getApiVersion()).isEqualTo("2026-10");
                assertThat(event.getId()).isEqualTo("webhook-123");
            })
            .verifyComplete();
    }
    
    @Test
    @DisplayName("Should process webhook successfully with valid HMAC")
    void testProcessWebhookSuccess() throws InterruptedException {
        // Given
        String webhookPayload = """
            {
                "id": 12345,
                "email": "test@example.com",
                "first_name": "Test",
                "last_name": "Customer"
            }
            """;
        
        Map<String, String> headers = new HashMap<>();
        headers.put("X-Shopify-Topic", "customers/create");
        headers.put("X-Shopify-Shop-Domain", "test-shop.myshopify.com");
        headers.put("X-Shopify-Hmac-Sha256", sign(webhookPayload));
        headers.put("X-Shopify-Webhook-Id", "webhook-123");
        headers.put("X-Shopify-API-Version", "2026-10");
        
        
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<WebhookEvent> capturedEvent = new AtomicReference<>();
        
        TestWebhookHandler handler = new TestWebhookHandler("customers/create", event -> {
            capturedEvent.set(event);
            latch.countDown();
            return Mono.empty();
        });
        
        handlers.add(handler);
        
        // When
        Mono<WebhookEvent> result = webhookProcessor.processWebhook(webhookPayload, headers);
        
        // Then
        StepVerifier.create(result)
            .assertNext(event -> {
                assertThat(event).isNotNull();
                assertThat(event.getTopic()).isEqualTo("customers/create");
                assertThat(event.getShop()).isEqualTo("test-shop.myshopify.com");
            })
            .verifyComplete();
        
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        
        WebhookEvent event = capturedEvent.get();
        assertThat(event).isNotNull();
        assertThat(event.getTopic()).isEqualTo("customers/create");
        assertThat(event.getShop()).isEqualTo("test-shop.myshopify.com");
        assertThat(event.getId()).isEqualTo("webhook-123");
        assertThat(event.getApiVersion()).isEqualTo("2026-10");
        assertThat(event.getPayload()).isNotNull();
        assertThat(event.getPayload().get("email").asText()).isEqualTo("test@example.com");
    }
    
    @Test
    @DisplayName("Should reject webhook with invalid HMAC")
    void testRejectInvalidHmac() {
        // Given
        String webhookPayload = """
            {
                "id": 12345,
                "email": "test@example.com"
            }
            """;
        
        Map<String, String> headers = Map.of(
            "X-Shopify-Topic", "customers/create",
            "X-Shopify-Shop-Domain", "test-shop.myshopify.com",
            "X-Shopify-Hmac-Sha256", "invalid-hmac"
        );
        
        // When
        Mono<WebhookEvent> result = webhookProcessor.processWebhook(webhookPayload, headers);
        
        // Then
        StepVerifier.create(result)
            .expectError(ShopifyApiException.class)
            .verify();
    }
    
    @Test
    @DisplayName("Should reject a delivery without an HMAC header")
    void testMissingHeaders() {
        // Given
        String webhookPayload = """
            {
                "id": 12345
            }
            """;
        
        Map<String, String> headers = Map.of(
            "X-Shopify-Topic", "customers/create"
            // Missing X-Shopify-Shop-Domain and X-Shopify-Hmac-Sha256
        );
        
        
        // When
        Mono<WebhookEvent> result = webhookProcessor.processWebhook(webhookPayload, headers);
        
        // Then: without a signature the delivery cannot be verified and is not processed
        StepVerifier.create(result)
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("signature verification failed"))
            .verify();
    }
    
    @Test
    @DisplayName("Should handle wildcard handlers")
    void testWildcardHandler() throws InterruptedException {
        // Given
        String webhookPayload = """
            {
                "id": 12345,
                "title": "Test Product"
            }
            """;
        
        Map<String, String> headers = Map.of(
            "X-Shopify-Topic", "products/create",
            "X-Shopify-Shop-Domain", "test-shop.myshopify.com",
            "X-Shopify-Hmac-Sha256", sign(webhookPayload)
        );
        
        
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> capturedTopic = new AtomicReference<>();
        
        TestWebhookHandler wildcardHandler = new TestWebhookHandler("*", event -> {
            capturedTopic.set(event.getTopic());
            latch.countDown();
            return Mono.empty();
        });
        
        handlers.add(wildcardHandler);
        
        // When
        Mono<WebhookEvent> result = webhookProcessor.processWebhook(webhookPayload, headers);
        
        // Then
        StepVerifier.create(result)
            .assertNext(event -> assertThat(event.getTopic()).isEqualTo("products/create"))
            .verifyComplete();
        
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertThat(capturedTopic.get()).isEqualTo("products/create");
    }
    
    @Test
    @DisplayName("Should handle multiple handlers for same topic")
    void testMultipleHandlers() throws InterruptedException {
        // Given
        String webhookPayload = """
            {
                "id": 12345,
                "name": "#1001"
            }
            """;
        
        Map<String, String> headers = Map.of(
            "X-Shopify-Topic", "orders/create",
            "X-Shopify-Shop-Domain", "test-shop.myshopify.com",
            "X-Shopify-Hmac-Sha256", sign(webhookPayload)
        );
        
        
        CountDownLatch latch = new CountDownLatch(2);
        AtomicReference<Integer> handlerCount = new AtomicReference<>(0);
        
        TestWebhookHandler handler1 = new TestWebhookHandler("orders/create", event -> {
            handlerCount.updateAndGet(v -> v + 1);
            latch.countDown();
            return Mono.empty();
        });
        
        TestWebhookHandler handler2 = new TestWebhookHandler("orders/create", event -> {
            handlerCount.updateAndGet(v -> v + 1);
            latch.countDown();
            return Mono.empty();
        });
        
        handlers.add(handler1);
        handlers.add(handler2);
        
        // When
        Mono<WebhookEvent> result = webhookProcessor.processWebhook(webhookPayload, headers);
        
        // Then
        StepVerifier.create(result)
            .assertNext(event -> assertThat(event).isNotNull())
            .verifyComplete();
        
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        assertThat(handlerCount.get()).isEqualTo(2);
    }
    
    @Test
    @DisplayName("Should handle handler errors gracefully")
    void testHandlerError() {
        // Given
        String webhookPayload = """
            {
                "id": 12345
            }
            """;
        
        Map<String, String> headers = Map.of(
            "X-Shopify-Topic", "orders/paid",
            "X-Shopify-Shop-Domain", "test-shop.myshopify.com",
            "X-Shopify-Hmac-Sha256", sign(webhookPayload)
        );
        
        
        TestWebhookHandler errorHandler = new TestWebhookHandler("orders/paid", event -> {
            return Mono.error(new RuntimeException("Handler error"));
        });
        
        handlers.add(errorHandler);
        
        // When
        Mono<WebhookEvent> result = webhookProcessor.processWebhook(webhookPayload, headers);
        
        // Then - The processor should still return the event, but log the handler error
        StepVerifier.create(result)
            .assertNext(event -> assertThat(event).isNotNull())
            .verifyComplete();
    }
    
    @Test
    @DisplayName("Should parse webhook event correctly")
    void testWebhookEventParsing() throws InterruptedException {
        // Given
        String webhookPayload = """
            {
                "id": 12345,
                "line_items": [
                    {
                        "id": 1,
                        "title": "Product 1",
                        "quantity": 2
                    },
                    {
                        "id": 2,
                        "title": "Product 2",
                        "quantity": 1
                    }
                ],
                "customer": {
                    "id": 67890,
                    "email": "customer@example.com"
                }
            }
            """;
        
        Map<String, String> headers = Map.of(
            "X-Shopify-Topic", "orders/fulfilled",
            "X-Shopify-Shop-Domain", "test-shop.myshopify.com",
            "X-Shopify-Hmac-Sha256", sign(webhookPayload),
            "X-Shopify-Triggered-At", "2024-01-15T10:00:00Z"
        );
        
        
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<WebhookEvent> capturedEvent = new AtomicReference<>();
        
        TestWebhookHandler handler = new TestWebhookHandler("orders/fulfilled", event -> {
            capturedEvent.set(event);
            latch.countDown();
            return Mono.empty();
        });
        
        handlers.add(handler);
        
        // When
        Mono<WebhookEvent> result = webhookProcessor.processWebhook(webhookPayload, headers);
        
        // Then
        StepVerifier.create(result)
            .assertNext(event -> assertThat(event).isNotNull())
            .verifyComplete();
        
        assertTrue(latch.await(5, TimeUnit.SECONDS));
        
        WebhookEvent event = capturedEvent.get();
        assertThat(event.getPayload()).isNotNull();
        assertThat(event.getPayload().has("line_items")).isTrue();
        assertThat(event.getPayload().get("customer").get("email").asText()).isEqualTo("customer@example.com");
        assertThat(event.getHeaders().get("X-Shopify-Triggered-At")).isEqualTo("2024-01-15T10:00:00Z");
    }
    
    @Test
    @DisplayName("Should neither parse nor dispatch a delivery before its signature is verified")
    void testNothingIsParsedBeforeVerification() {
        ObjectMapper spiedMapper = spy(new ObjectMapper());
        ShopifyAuthContext context = ShopifyAuthContext.builder()
            .apiKey("test-api-key")
            .apiSecretKey(API_SECRET)
            .hostName("test-app.example.com")
            .build();
        AtomicReference<WebhookEvent> handled = new AtomicReference<>();
        handlers.add(new TestWebhookHandler("*", event -> {
            handled.set(event);
            return Mono.empty();
        }));
        WebhookProcessor processor = new WebhookProcessor(
            context, new ShopifyOAuth(context, httpClientService, new ObjectMapper()), spiedMapper, handlers);
        // Not JSON: parsing it would fail with another error than the one expected here
        byte[] body = "{\"id\":1,, not json".getBytes(StandardCharsets.UTF_8);

        StepVerifier.create(processor.processWebhook(body, delivery(sign("{\"id\":1}", API_SECRET))))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("signature verification failed"))
            .verify();
        StepVerifier.create(processor.processWebhook(new String(body, StandardCharsets.UTF_8), delivery(null)))
            .expectErrorSatisfies(error -> assertThat(error).hasMessageContaining("signature verification failed"))
            .verify();

        verifyNoInteractions(spiedMapper);
        assertThat(handled.get()).isNull();

        // The same body with its own signature passes the check and fails in the parser, after it
        StepVerifier.create(processor.processWebhook(body, delivery(sign(body, API_SECRET))))
            .expectErrorSatisfies(error -> assertThat(error).hasMessageContaining("Failed to parse webhook event"))
            .verify();
        assertThat(handled.get()).isNull();
    }

    @Test
    @DisplayName("Should verify the received bytes, and the UTF-8 bytes of a body given as String")
    void testBytesAndStringBodies() {
        String payload = "{\"id\":1,\"note\":\"Größe 42, café\"}";
        byte[] utf8 = payload.getBytes(StandardCharsets.UTF_8);
        byte[] latin1 = payload.getBytes(StandardCharsets.ISO_8859_1);

        // Bytes, UTF-8
        StepVerifier.create(webhookProcessor.processWebhook(utf8, delivery(sign(utf8, API_SECRET))))
            .assertNext(event -> {
                assertThat(event.getVerified()).isTrue();
                assertThat(event.getRawBody()).isEqualTo(payload);
                assertThat(event.getPayload().get("note").asText()).isEqualTo("Größe 42, café");
            })
            .verifyComplete();

        // Bytes in the charset that Content-Type declares, signed over those bytes
        Map<String, String> latin1Delivery = delivery(sign(latin1, API_SECRET));
        latin1Delivery.put("content-type", "application/json; charset=ISO-8859-1");
        StepVerifier.create(webhookProcessor.processWebhook(latin1, latin1Delivery))
            .assertNext(event -> assertThat(event.getPayload().get("note").asText()).isEqualTo("Größe 42, café"))
            .verifyComplete();
        assertThat(webhookProcessor.verifyWebhookSignature(latin1, sign(latin1, API_SECRET))).isTrue();
        assertThat(webhookProcessor.verifyWebhookSignature(latin1, sign(utf8, API_SECRET))).isFalse();

        // A String body is hashed as UTF-8: the signature over the UTF-8 bytes matches, the other does not
        StepVerifier.create(webhookProcessor.processWebhook(payload, delivery(sign(utf8, API_SECRET))))
            .assertNext(event -> assertThat(event.getRawBody()).isEqualTo(payload))
            .verifyComplete();
        StepVerifier.create(webhookProcessor.processWebhook(payload, delivery(sign(latin1, API_SECRET))))
            .expectError(ShopifyApiException.class)
            .verify();
    }

    private static String sign(byte[] payload, String secret) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return Base64.getEncoder().encodeToString(mac.doFinal(payload));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // Test webhook handler implementation
    private static class TestWebhookHandler implements WebhookHandler {
        private final String topic;
        private final HandlerFunction handlerFunction;
        
        public TestWebhookHandler(String topic, HandlerFunction handlerFunction) {
            this.topic = topic;
            this.handlerFunction = handlerFunction;
        }
        
        @Override
        public boolean canHandle(WebhookEvent event) {
            return "*".equals(topic) || topic.equals(event.getTopic());
        }
        
        @Override
        public Mono<Void> handle(WebhookEvent event) {
            return handlerFunction.handle(event);
        }
        
        @Override
        public WebhookEventType[] getSupportedEventTypes() {
            return null;
        }
    }
    
    @FunctionalInterface
    private interface HandlerFunction {
        Mono<Void> handle(WebhookEvent event);
    }
}