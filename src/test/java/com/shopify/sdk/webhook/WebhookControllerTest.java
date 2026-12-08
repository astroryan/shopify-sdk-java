package com.shopify.sdk.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopify.sdk.auth.ShopifyOAuth;
import com.shopify.sdk.client.HttpClientConfig;
import com.shopify.sdk.client.HttpClientService;
import com.shopify.sdk.config.ShopifyAuthContext;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The webhook endpoint with the real processor and HMAC check: the request headers arrive as the
 * servlet container delivers them, and no endpoint processes a delivery without verification.
 */
class WebhookControllerTest {

    private static final String API_SECRET = "test-api-secret";
    private static final String PAYLOAD = "{\"id\":820982911946154508,\"email\":\"jon@example.com\"}";

    private final AtomicInteger handled = new AtomicInteger();
    private WebhookController controller;

    @BeforeEach
    void setUp() {
        ShopifyAuthContext context = ShopifyAuthContext.builder()
            .apiKey("test-api-key")
            .apiSecretKey(API_SECRET)
            .hostName("test-app.example.com")
            .build();
        ObjectMapper objectMapper = new ObjectMapper();
        ShopifyOAuth oauth = new ShopifyOAuth(context, new HttpClientService(new HttpClientConfig()), objectMapper);
        WebhookHandler countingHandler = new WebhookHandler() {
            @Override
            public boolean canHandle(WebhookEvent event) {
                return true;
            }

            @Override
            public reactor.core.publisher.Mono<Void> handle(WebhookEvent event) {
                handled.incrementAndGet();
                return reactor.core.publisher.Mono.empty();
            }

            @Override
            public WebhookEventType[] getSupportedEventTypes() {
                return null;
            }
        };
        controller = new WebhookController(new WebhookProcessor(context, oauth, objectMapper, List.of(countingHandler)));
    }

    private static String sign(String payload, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        return Base64.getEncoder().encodeToString(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
    }

    // Header names as Shopify documents them
    private MockHttpServletRequest delivery(String hmac) {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/webhooks/shopify");
        request.addHeader("X-Shopify-Topic", "orders/create");
        request.addHeader("X-Shopify-Shop-Domain", "snowdevil.myshopify.com");
        request.addHeader("X-Shopify-API-Version", "2026-10");
        request.addHeader("X-Shopify-Webhook-Id", "b54557e4-bdd9-4b37-8a5f-bf7d70bcd043");
        if (hmac != null) {
            request.addHeader("X-Shopify-Hmac-SHA256", hmac);
        }
        return request;
    }

    @Test
    @DisplayName("Should process a delivery signed with the app secret and answer 200")
    void acceptsSignedDelivery() throws Exception {
        ResponseEntity<String> response = controller.handleWebhook(PAYLOAD, delivery(sign(PAYLOAD, API_SECRET)))
            .block(Duration.ofSeconds(5));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(handled.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should not process a delivery with a wrong or missing signature")
    void rejectsUnsignedDelivery() throws Exception {
        ResponseEntity<String> wrongKey = controller.handleWebhook(PAYLOAD, delivery(sign(PAYLOAD, "another-key")))
            .block(Duration.ofSeconds(5));
        ResponseEntity<String> noSignature = controller.handleWebhook(PAYLOAD, delivery(null))
            .block(Duration.ofSeconds(5));
        // The signature of another body
        ResponseEntity<String> tampered = controller.handleWebhook(PAYLOAD.replace("jon@", "eve@"), delivery(sign(PAYLOAD, API_SECRET)))
            .block(Duration.ofSeconds(5));

        assertThat(wrongKey.getStatusCode().is2xxSuccessful()).isFalse();
        assertThat(noSignature.getStatusCode().is2xxSuccessful()).isFalse();
        assertThat(tampered.getStatusCode().is2xxSuccessful()).isFalse();
        assertThat(handled.get()).isZero();
    }

    @Test
    @DisplayName("Should have one POST endpoint for deliveries and none that skips verification")
    void hasNoUnverifiedEndpoint() {
        List<String> postPaths = new ArrayList<>();
        for (Method method : WebhookController.class.getDeclaredMethods()) {
            RequestMapping mapping = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
            if (mapping != null && Arrays.asList(mapping.method()).contains(RequestMethod.POST)) {
                postPaths.addAll(Arrays.asList(mapping.path()));
            }
        }

        // The delivery endpoint and the statistics reset; /test, which processed without verification, is gone
        assertThat(postPaths).containsExactlyInAnyOrder("", "/", "/stats/reset");
    }
}
