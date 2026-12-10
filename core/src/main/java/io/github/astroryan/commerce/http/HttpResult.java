package io.github.astroryan.commerce.http;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * One HTTP response, with the body as bytes.
 *
 * @param headers never null
 * @param body    never null; empty for a response without a body
 */
public record HttpResult(int status, Map<String, List<String>> headers, byte[] body) {

    public HttpResult {
        headers = headers != null ? headers : Map.of();
        body = body != null ? body : new byte[0];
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

    /** The body as UTF-8 text. */
    public String bodyText() {
        return new String(body, StandardCharsets.UTF_8);
    }

    public boolean isSuccess() {
        return status >= 200 && status < 300;
    }

    /** For logs: the status, the names of the headers and the length of the body, never their content. */
    @Override
    public String toString() {
        return "HttpResult[" + status + ", headers=" + headers.keySet() + ", body=" + body.length + " bytes]";
    }
}
