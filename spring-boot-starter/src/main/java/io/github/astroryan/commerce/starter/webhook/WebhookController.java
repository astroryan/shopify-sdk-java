package io.github.astroryan.commerce.starter.webhook;

import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.shopify.webhook.ShopifyWebhookVerifier;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.util.MultiValueMap;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * The endpoint for Shopify's webhook deliveries. A delivery is verified before anything reads it, and
 * only a verified one reaches the {@link WebhookHandler} beans.
 *
 * <p>The auto-configuration does not register this controller: an application imports it or finds
 * it with its component scan, and sets {@code commerce.shopify.webhook.enabled=true}.
 */
@RestController
@RequestMapping("/webhooks/shopify")
@ConditionalOnProperty(name = "commerce.shopify.webhook.enabled", havingValue = "true")
public class WebhookController {

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);

    private final ShopifyWebhookVerifier verifier;
    private final List<WebhookHandler> handlers;

    public WebhookController(ShopifyWebhookVerifier verifier, List<WebhookHandler> handlers) {
        this.verifier = verifier;
        this.handlers = List.copyOf(handlers);
    }

    /**
     * @param body the request body as the bytes that were received: the signature is computed over
     *             them, so they must not be decoded and encoded again on the way
     */
    @PostMapping({"", "/"})
    public ResponseEntity<String> receive(@RequestBody(required = false) byte[] body,
                                          @RequestHeader MultiValueMap<String, String> headers,
                                          @RequestParam Map<String, String> query) {
        VerifiedWebhook webhook;
        try {
            webhook = verifier.verify(new WebhookRequest(body == null ? new byte[0] : body, headers, query));
        } catch (WebhookVerificationException e) {
            log.warn("Refused a Shopify webhook delivery: {}", e.getMessage());
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Webhook verification failed");
        }
        try {
            for (WebhookHandler handler : handlers) {
                handler.handle(webhook);
            }
        } catch (RuntimeException e) {
            log.error("A handler failed for the Shopify webhook {} of {}", webhook.topic(), webhook.store(), e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body("Webhook handling failed");
        }
        return webhook.replyBody()
            .map(reply -> ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(new String(reply, StandardCharsets.UTF_8)))
            .orElseGet(() -> ResponseEntity.ok("Webhook processed successfully"));
    }
}
