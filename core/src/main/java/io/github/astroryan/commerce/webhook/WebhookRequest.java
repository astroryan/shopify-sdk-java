package io.github.astroryan.commerce.webhook;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A webhook delivery exactly as it arrived. It is a snapshot: the bytes are copied when the request
 * is made and again whenever {@link #body()} hands them out, so nothing a caller or a handler does
 * to an array changes what was verified or what the next reader gets.
 *
 * @param body    the bytes of the request body, before any decoding or parsing: signatures are
 *                computed over these bytes
 * @param headers the request headers; names may be in any case
 * @param query   the query parameters of the request URL
 */
public record WebhookRequest(byte[] body, Map<String, List<String>> headers, Map<String, String> query) {

    public WebhookRequest {
        body = body != null ? body.clone() : new byte[0];
        Map<String, List<String>> copy = new LinkedHashMap<>();
        if (headers != null) {
            headers.forEach((name, values) -> copy.put(name, List.copyOf(values)));
        }
        headers = Collections.unmodifiableMap(copy);
        query = query != null ? Collections.unmodifiableMap(new LinkedHashMap<>(query)) : Map.of();
    }

    /** A copy of the bytes that arrived. A verifier reads it once and works on that array. */
    @Override
    public byte[] body() {
        return body.clone();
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

    /**
     * For logs: the length of the body and the names of the headers and query parameters. Never a
     * value: a header holds the signature or the platform's shared key, and the body customer data.
     */
    @Override
    public String toString() {
        return "WebhookRequest[body=" + body.length + " bytes, headers=" + headers.keySet()
            + ", query=" + query.keySet() + "]";
    }
}
