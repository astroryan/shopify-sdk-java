package io.github.astroryan.commerce.starter.webhook;

import io.github.astroryan.commerce.error.WebhookVerificationException;
import io.github.astroryan.commerce.webhook.VerifiedWebhook;
import io.github.astroryan.commerce.webhook.WebhookRequest;
import io.github.astroryan.commerce.webhook.WebhookVerifier;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The endpoint for the webhook deliveries of every active platform:
 * {@code POST /webhooks/shopify}, {@code /webhooks/shopline-global}, {@code /webhooks/shopline-asia}
 * and {@code /webhooks/cafe24}.
 *
 * <p>A delivery goes to the platform's verifier as it arrived: the bytes of the body read from the
 * request, every header, and the parameters of the query string. This class parses nothing of the
 * body and has no mapper. Only a delivery the verifier accepted reaches the {@link WebhookHandler}
 * beans; there is no path around the verifier.
 *
 * <table>
 *   <caption>Answers</caption>
 *   <tr><td>404</td><td>the platform is not active in this application, or the name is no platform</td></tr>
 *   <tr><td>401</td><td>the verifier refused the delivery; no handler saw it</td></tr>
 *   <tr><td>200, {@code text/plain}</td><td>the verifier's reply body (a subscription handshake); no handler is called</td></tr>
 *   <tr><td>200, empty</td><td>verified, and every handler returned</td></tr>
 *   <tr><td>500</td><td>verified, and a handler failed; the platform delivers again</td></tr>
 * </table>
 *
 * <p>The auto-configuration registers this controller when {@code commerce.webhook.enabled=true}.
 */
@RestController
public class WebhookController {

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);

    private final Map<String, WebhookVerifier> verifiers = new HashMap<>();
    private final List<WebhookHandler> handlers;

    /** @throws IllegalArgumentException when two verifiers are for the same platform */
    public WebhookController(List<PlatformWebhookVerifier> verifiers, List<WebhookHandler> handlers) {
        for (PlatformWebhookVerifier verifier : verifiers) {
            if (this.verifiers.putIfAbsent(verifier.platform().key(), verifier.verifier()) != null) {
                throw new IllegalArgumentException("Two webhook verifiers are registered for " + verifier.platform());
            }
        }
        this.handlers = List.copyOf(handlers);
    }

    @PostMapping({"/webhooks/{platform}", "/webhooks/{platform}/"})
    public ResponseEntity<byte[]> receive(@PathVariable("platform") String platform, HttpServletRequest request) throws IOException {
        WebhookVerifier verifier = verifiers.get(platform);
        if (verifier == null) {
            log.debug("Refused a webhook delivery for '{}': the platform is not active", platform);
            return answer(HttpStatus.NOT_FOUND, "No webhook endpoint for this platform");
        }

        // The stream, not a converted body: the signature is computed over the bytes that arrived
        byte[] body = request.getInputStream().readAllBytes();
        VerifiedWebhook webhook;
        try {
            webhook = verifier.verify(new WebhookRequest(body, headers(request), query(request.getQueryString())));
        } catch (WebhookVerificationException e) {
            log.warn("Refused a {} webhook delivery: {}", platform, e.getMessage());
            return answer(HttpStatus.UNAUTHORIZED, "Webhook verification failed");
        }

        if (webhook.replyBody().isPresent()) {
            // A subscription handshake: the platform reads the answer, and it is no event
            return ResponseEntity.ok().contentType(MediaType.TEXT_PLAIN).body(webhook.replyBody().get());
        }
        try {
            for (WebhookHandler handler : handlers) {
                handler.handle(webhook);
            }
        } catch (RuntimeException e) {
            log.error("A handler failed for the {} webhook {} of {}", platform, webhook.topic(), webhook.store(), e);
            return answer(HttpStatus.INTERNAL_SERVER_ERROR, "Webhook handling failed");
        }
        return ResponseEntity.ok().build();
    }

    private static ResponseEntity<byte[]> answer(HttpStatus status, String text) {
        return ResponseEntity.status(status).contentType(MediaType.TEXT_PLAIN).body(text.getBytes(StandardCharsets.UTF_8));
    }

    private static Map<String, List<String>> headers(HttpServletRequest request) {
        Map<String, List<String>> headers = new LinkedHashMap<>();
        for (String name : Collections.list(request.getHeaderNames())) {
            headers.put(name, Collections.list(request.getHeaders(name)));
        }
        return headers;
    }

    /**
     * The parameters of the query string alone, percent-decoded; the first value of a name counts.
     * Not the request's parameter map: for a form body that would read the body.
     */
    private static Map<String, String> query(String queryString) {
        Map<String, String> query = new LinkedHashMap<>();
        if (queryString == null) {
            return query;
        }
        for (String pair : queryString.split("&")) {
            if (pair.isEmpty()) {
                continue;
            }
            int equals = pair.indexOf('=');
            String name = equals < 0 ? pair : pair.substring(0, equals);
            String value = equals < 0 ? "" : pair.substring(equals + 1);
            query.putIfAbsent(decode(name), decode(value));
        }
        return query;
    }

    private static String decode(String text) {
        try {
            return URLDecoder.decode(text, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            // Not percent-encoding: the verifier gets the text as it was sent
            return text;
        }
    }
}
