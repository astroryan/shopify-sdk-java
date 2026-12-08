package io.github.astroryan.commerce.api.standin;

import java.util.List;
import java.util.Map;

/** Stand-in for {@code io.github.astroryan.commerce.webhook.WebhookRequest}. */
public record WebhookRequest(byte[] body, Map<String, List<String>> headers, Map<String, String> query) {
}
