package io.github.astroryan.commerce.http;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One HTTP request, with the body as bytes.
 *
 * @param method  the HTTP method in upper case
 * @param headers header names as they are sent; never null
 * @param body    null for a request without a body
 */
public record HttpCall(String method, URI uri, Map<String, List<String>> headers, byte[] body) {

    public HttpCall {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(uri, "uri");
        headers = headers != null ? headers : Map.of();
    }

    /** A copy of this call with the header set to the one value, replacing any value it had. */
    public HttpCall withHeader(String name, String value) {
        Map<String, List<String>> copy = new LinkedHashMap<>();
        headers.forEach((key, values) -> {
            if (!key.equalsIgnoreCase(name)) {
                copy.put(key, new ArrayList<>(values));
            }
        });
        copy.put(name, List.of(value));
        return new HttpCall(method, uri, copy, body);
    }
}
