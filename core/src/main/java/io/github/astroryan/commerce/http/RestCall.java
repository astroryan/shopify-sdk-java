package io.github.astroryan.commerce.http;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One REST operation as generated code describes it. It holds no HTTP logic and names no store:
 * the {@link RestInvoker} of a store adds the base URL, fills and encodes the path and the query,
 * and runs the call through the pipeline.
 *
 * @param operation    the name of the operation for listeners and logs; generated code gives the
 *                     {@code operationId} of the specification
 * @param pathTemplate the path after the store's base URL as the specification writes it, for
 *                     example {@code /products/{product_id}.json}
 * @param pathParams   the values of the {@code {name}} parts of the path, not yet encoded
 * @param queryParams  query parameters, not yet encoded; a name with several values is sent once per value
 * @param headers      headers of this operation only; credentials are added by the pipeline
 * @param body         written as JSON with the SDK's mapper; null for no body
 */
public record RestCall(String operation, String method, String pathTemplate, Map<String, String> pathParams,
                       Map<String, List<String>> queryParams, Map<String, String> headers, Object body,
                       ReplaySafety replaySafety) {

    public RestCall {
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(pathTemplate, "pathTemplate");
        Objects.requireNonNull(replaySafety, "replaySafety");
        pathParams = pathParams != null ? pathParams : Map.of();
        queryParams = queryParams != null ? queryParams : Map.of();
        headers = headers != null ? headers : Map.of();
    }

    /**
     * @param method       upper case, for example {@code GET}
     * @param pathTemplate as in the specification, for example {@code /products/{product_id}.json}
     */
    public static Builder builder(String method, String pathTemplate) {
        return new Builder(method, pathTemplate);
    }

    /**
     * For logs: the operation, the method, the path template and the names of the parameters and
     * headers. Never a value: a query parameter, a header or the body can hold a secret.
     */
    @Override
    public String toString() {
        return "RestCall[" + operation + ": " + method + " " + pathTemplate + ", query=" + queryParams.keySet()
            + ", headers=" + headers.keySet() + ", body=" + (body == null ? "none" : body.getClass().getSimpleName())
            + ", replaySafety=" + replaySafety + "]";
    }

    public static final class Builder {

        private final String method;
        private final String pathTemplate;
        private String operation;
        private final Map<String, String> pathParams = new LinkedHashMap<>();
        private final Map<String, List<String>> queryParams = new LinkedHashMap<>();
        private final Map<String, String> headers = new LinkedHashMap<>();
        private Object body;
        private ReplaySafety replaySafety;

        private Builder(String method, String pathTemplate) {
            this.method = method;
            this.pathTemplate = pathTemplate;
        }

        public Builder operation(String operation) {
            this.operation = operation;
            return this;
        }

        /** Without it {@code GET} and {@code HEAD} are safe to send again and every other method is not. */
        public Builder replaySafety(ReplaySafety replaySafety) {
            this.replaySafety = replaySafety;
            return this;
        }

        /** The value is written with {@code String.valueOf} and percent-encoded by the invoker. */
        public Builder pathParam(String name, Object value) {
            pathParams.put(name, String.valueOf(Objects.requireNonNull(value, name)));
            return this;
        }

        /** A null value adds nothing. Calling it again with the same name adds a second value. */
        public Builder queryParam(String name, Object value) {
            if (value != null) {
                queryParams.computeIfAbsent(name, key -> new ArrayList<>()).add(String.valueOf(value));
            }
            return this;
        }

        /** A null value adds nothing. */
        public Builder header(String name, Object value) {
            if (value != null) {
                headers.put(name, String.valueOf(value));
            }
            return this;
        }

        public Builder body(Object body) {
            this.body = body;
            return this;
        }

        public RestCall build() {
            return new RestCall(operation != null ? operation : method + " " + pathTemplate, method, pathTemplate,
                pathParams, queryParams, headers, body,
                replaySafety != null ? replaySafety : ReplaySafety.ofHttpMethod(method));
        }
    }
}
