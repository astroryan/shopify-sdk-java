package io.github.astroryan.commerce.webhook;

import java.util.List;
import java.util.Map;

/**
 * A webhook delivery exactly as it arrived.
 *
 * @param body    the bytes of the request body, before any decoding or parsing: signatures are
 *                computed over these bytes
 * @param headers the request headers; names may be in any case
 * @param query   the query parameters of the request URL
 */
public record WebhookRequest(byte[] body, Map<String, List<String>> headers, Map<String, String> query) {

    public WebhookRequest {
        body = body != null ? body : new byte[0];
        headers = headers != null ? headers : Map.of();
        query = query != null ? query : Map.of();
    }

    /** The first value of the header, whatever the case of its name, or null. */
    public String header(String name) {
        for (Map.Entry<String, List<String>> header : headers.entrySet()) {
            if (header.getKey().equalsIgnoreCase(name) && !header.getValue().isEmpty()) {
                return header.getValue().get(0);
            }
        }
        return null;
    }
}
