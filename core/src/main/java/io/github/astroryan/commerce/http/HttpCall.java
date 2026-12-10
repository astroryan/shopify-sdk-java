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

    /**
     * For logs: the method, the address without its query, the names of the headers and the length
     * of the body. Never a header value, a query string or the body: they hold tokens, and a token
     * endpoint takes the client secret in its query.
     */
    @Override
    public String toString() {
        return "HttpCall[" + method + " " + redact(uri) + ", headers=" + headers.keySet()
            + ", body=" + (body == null ? "none" : body.length + " bytes") + "]";
    }

    /** The address without user information, query and fragment; a query is shown as {@code ?…}. */
    static String redact(URI uri) {
        StringBuilder text = new StringBuilder();
        if (uri.getScheme() != null) {
            text.append(uri.getScheme()).append("://");
        }
        if (uri.getHost() != null) {
            text.append(uri.getHost());
        }
        if (uri.getPort() >= 0) {
            text.append(':').append(uri.getPort());
        }
        if (uri.getRawPath() != null) {
            text.append(uri.getRawPath());
        }
        if (uri.getRawQuery() != null) {
            text.append("?…");
        }
        return text.toString();
    }
}
