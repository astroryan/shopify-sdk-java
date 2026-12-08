package io.github.astroryan.commerce.shopify.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.auth.ShopifyOAuth;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Service for processing Shopify webhooks.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookProcessor {
    
    private final ShopifyAuthContext context;
    private final ShopifyOAuth shopifyOAuth;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;
    private final List<WebhookHandler> webhookHandlers;
    
    // Statistics
    private final AtomicLong totalReceived = new AtomicLong(0);
    private final AtomicLong totalProcessed = new AtomicLong(0);
    private final AtomicLong totalFailed = new AtomicLong(0);
    private final Map<String, AtomicLong> eventTypeStats = new ConcurrentHashMap<>();
    
    /**
     * Processes a webhook request whose body is given as the bytes that were received.
     * This is the form to use for a delivery from Shopify: the HMAC is computed over exactly
     * these bytes, and the body is decoded and parsed only after the check succeeded.
     *
     * @param rawBody the bytes of the request body, before any decoding
     * @param headers the request headers; a charset in {@code Content-Type} is used to decode the
     *                body after verification (UTF-8 when there is none)
     * @return Mono containing the processed webhook event
     */
    public Mono<WebhookEvent> processWebhook(byte[] rawBody, Map<String, String> headers) {
        return process(rawBody, null, headers);
    }

    /**
     * Processes a webhook request whose body is given as text.
     *
     * <p>The HMAC is computed over the UTF-8 bytes of {@code rawBody}. They equal the received
     * bytes only when the delivery arrived as UTF-8 and was decoded as UTF-8; a body that arrived
     * in another charset fails the check. Prefer {@link #processWebhook(byte[], Map)}.
     *
     * @param rawBody the raw request body
     * @param headers the request headers
     * @return Mono containing the processed webhook event
     */
    public Mono<WebhookEvent> processWebhook(String rawBody, Map<String, String> headers) {
        return process(rawBody != null ? rawBody.getBytes(StandardCharsets.UTF_8) : null, rawBody, headers);
    }

    private Mono<WebhookEvent> process(byte[] rawBytes, String rawText, Map<String, String> headers) {
        totalReceived.incrementAndGet();

        return Mono.fromSupplier(() -> verifyAndParse(rawBytes, rawText, headers))
            .flatMap(this::routeToHandlers)
            .doOnSuccess(event -> {
                totalProcessed.incrementAndGet();
                if (event.getEventType() != null) {
                    eventTypeStats.computeIfAbsent(event.getEventType().getTopic(), k -> new AtomicLong(0))
                        .incrementAndGet();
                }
                log.debug("Successfully processed webhook: {} for shop: {}", 
                    event.getTopic(), event.getShop());
            })
            .doOnError(error -> {
                totalFailed.incrementAndGet();
                log.error("Failed to process webhook", error);
            });
    }
    
    /**
     * @param rawBody the raw request body
     * @param headers the request headers
     * @return Mono containing the processed webhook event
     * @deprecated A delivery is never processed without a successful HMAC check any more.
     *             This method verifies the signature exactly as
     *             {@link #processWebhook(String, Map)} does; call that method.
     */
    @Deprecated
    public Mono<WebhookEvent> processWebhookWithoutVerification(String rawBody, Map<String, String> headers) {
        return processWebhook(rawBody, headers);
    }

    /**
     * Verifies a webhook signature with the webhook secret, or with the API secret key when no
     * webhook secret is configured. The UTF-8 bytes of {@code rawBody} are hashed; see
     * {@link #verifyWebhookSignature(byte[], String)} for the received bytes.
     *
     * @param rawBody the raw request body
     * @param hmacSignature the HMAC signature from header
     * @return true if verification succeeds; false when the signature does not match, is missing,
     *         or no secret is configured
     */
    public boolean verifyWebhookSignature(String rawBody, String hmacSignature) {
        return shopifyOAuth.validateWebhook(rawBody, hmacSignature);
    }

    /**
     * Verifies a webhook signature over the bytes of the request body as they were received.
     *
     * @param rawBody the bytes of the request body, before any decoding
     * @param hmacSignature the HMAC signature from header
     * @return true if verification succeeds; false when the signature does not match, is missing,
     *         or no secret is configured
     */
    public boolean verifyWebhookSignature(byte[] rawBody, String hmacSignature) {
        return shopifyOAuth.validateWebhook(rawBody, hmacSignature);
    }
    
    /**
     * Gets webhook processing statistics.
     *
     * @return webhook statistics
     */
    public WebhookStats getStats() {
        return WebhookStats.builder()
            .totalReceived(totalReceived.get())
            .totalProcessed(totalProcessed.get())
            .totalFailed(totalFailed.get())
            .eventTypeStats(Map.copyOf(eventTypeStats))
            .build();
    }
    
    /**
     * Resets webhook processing statistics.
     */
    public void resetStats() {
        totalReceived.set(0);
        totalProcessed.set(0);
        totalFailed.set(0);
        eventTypeStats.clear();
        log.info("Webhook statistics reset");
    }
    
    // Verifies the signature over the received bytes first. The body is decoded and parsed only
    // after that, so that nothing of an unauthenticated request reaches the JSON parser or a handler.
    // rawText is the body as the caller gave it, or null when the caller gave the bytes.
    private WebhookEvent verifyAndParse(byte[] rawBytes, String rawText, Map<String, String> headers) {
        // Header names are case-insensitive: Shopify writes X-Shopify-Hmac-SHA256, HTTP/2 sends lower case
        Map<String, String> lookup = new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        headers.forEach((name, value) -> {
            if (name != null) {
                lookup.put(name, value);
            }
        });
        String topic = lookup.get("X-Shopify-Topic");
        String shop = lookup.get("X-Shopify-Shop-Domain");
        String hmacSignature = lookup.get("X-Shopify-Hmac-Sha256");
        String apiVersion = lookup.get("X-Shopify-API-Version");
        String webhookId = lookup.get("X-Shopify-Webhook-Id");
        String eventId = webhookId != null ? webhookId : UUID.randomUUID().toString();

        // Never skipped: without a secret to verify with, the delivery is rejected
        if (!shopifyOAuth.validateWebhook(rawBytes, hmacSignature)) {
            throw new ShopifyApiException("Webhook signature verification failed for event: " + eventId);
        }
        log.debug("Webhook signature verified for event: {}", eventId);

        try {
            String rawBody = rawText != null ? rawText : new String(rawBytes, bodyCharset(lookup.get("Content-Type")));

            JsonNode payload = null;
            if (!rawBody.trim().isEmpty()) {
                payload = objectMapper.readTree(rawBody);
            }

            WebhookEvent event = WebhookEvent.builder()
                .id(eventId)
                .topic(topic)
                .eventType(WebhookEventType.fromTopic(topic))
                .shop(shop)
                .rawBody(rawBody)
                .payload(payload)
                .headers(Map.copyOf(headers))
                .hmacSignature(hmacSignature)
                .apiVersion(apiVersion)
                .receivedAt(Instant.now())
                .verified(true)
                .processed(false)
                .build();

            log.debug("Parsed webhook event: {} from shop: {}", topic, shop);
            return event;

        } catch (Exception e) {
            log.error("Failed to parse webhook event", e);
            throw new ShopifyApiException("Failed to parse webhook event", e);
        }
    }

    // The charset the sender declared for the body; UTF-8 when it declared none or an unknown one
    private Charset bodyCharset(String contentType) {
        if (contentType != null) {
            try {
                Charset charset = MediaType.parseMediaType(contentType).getCharset();
                if (charset != null) {
                    return charset;
                }
            } catch (RuntimeException e) {
                log.debug("Cannot read a charset from Content-Type '{}', decoding the webhook body as UTF-8", contentType);
            }
        }
        return StandardCharsets.UTF_8;
    }
    
    private Mono<WebhookEvent> routeToHandlers(WebhookEvent event) {
        List<WebhookHandler> applicableHandlers = webhookHandlers.stream()
            .filter(handler -> handler.canHandle(event))
            .sorted(Comparator.comparingInt(WebhookHandler::getPriority))
            .toList();
        
        if (applicableHandlers.isEmpty()) {
            log.debug("No handlers found for webhook event: {}", event.getTopic());
            event.markAsProcessed();
            return Mono.just(event);
        }
        
        log.debug("Found {} handlers for webhook event: {}", applicableHandlers.size(), event.getTopic());
        
        return Flux.fromIterable(applicableHandlers)
            .flatMap(handler -> processWithHandler(handler, event))
            .then(Mono.fromRunnable(() -> event.markAsProcessed()))
            .thenReturn(event)
            .onErrorMap(error -> {
                event.markAsFailed(error.getMessage());
                return new ShopifyApiException("Failed to process webhook with handlers", error);
            });
    }
    
    private Mono<Void> processWithHandler(WebhookHandler handler, WebhookEvent event) {
        return handler.handle(event)
            .doOnSuccess(ignored -> log.debug("Handler {} successfully processed webhook: {}", 
                handler.getClass().getSimpleName(), event.getId()))
            .onErrorResume(error -> {
                log.error("Handler {} failed to process webhook: {}", 
                    handler.getClass().getSimpleName(), event.getId(), error);
                return handler.onError(event, error);
            });
    }
    
    /**
     * Webhook processing statistics.
     */
    @lombok.Data
    @lombok.Builder
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    public static class WebhookStats {
        private long totalReceived;
        private long totalProcessed;
        private long totalFailed;
        private Map<String, AtomicLong> eventTypeStats;
        
        public double getSuccessRate() {
            return totalReceived > 0 ? (double) totalProcessed / totalReceived * 100 : 0.0;
        }
        
        public double getFailureRate() {
            return totalReceived > 0 ? (double) totalFailed / totalReceived * 100 : 0.0;
        }
    }
}