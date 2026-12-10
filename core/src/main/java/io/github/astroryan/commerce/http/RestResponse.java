package io.github.astroryan.commerce.http;

import java.util.List;
import java.util.Map;

/**
 * The typed result of a REST operation with the response headers (a {@code link} header carries
 * the next page on some platforms).
 *
 * @param body null when the response has no body
 */
public record RestResponse<T>(int status, Map<String, List<String>> headers, T body) {

    /** The first value of the header, whatever the case of its name, or null. */
    public String header(String name) {
        return new HttpResult(status, headers, null).header(name);
    }

    /** For logs: the status, the names of the headers and the type of the body, never their content. */
    @Override
    public String toString() {
        return "RestResponse[" + status + ", headers=" + (headers == null ? "[]" : headers.keySet())
            + ", body=" + (body == null ? "none" : body.getClass().getSimpleName()) + "]";
    }
}
