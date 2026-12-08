package io.github.astroryan.commerce.http;

import io.github.astroryan.commerce.StoreRef;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * One REST operation as generated code describes it. It holds no HTTP logic: {@link RestInvoker}
 * adds the base URL of the store and runs it through the pipeline.
 *
 * @param operation    the name of the operation for listeners and logs
 * @param path         the path after the store's base URL, starting with {@code /}
 * @param query        query parameters, not yet encoded
 * @param headers      headers of this operation only; credentials are added by the pipeline
 * @param body         written as JSON with the SDK's mapper; null for no body
 */
public record RestCall(StoreRef store, String operation, String method, String path,
                       Map<String, List<String>> query, Map<String, String> headers, Object body,
                       ReplaySafety replaySafety) {

    public RestCall {
        Objects.requireNonNull(store, "store");
        Objects.requireNonNull(method, "method");
        Objects.requireNonNull(path, "path");
        Objects.requireNonNull(replaySafety, "replaySafety");
    }

    public static Builder builder(StoreRef store, String method, String path) {
        return new Builder(store, method, path);
    }

    public static final class Builder {

        private final StoreRef store;
        private final String method;
        private final String path;
        private String operation;
        private final Map<String, List<String>> query = new LinkedHashMap<>();
        private final Map<String, String> headers = new LinkedHashMap<>();
        private Object body;
        private ReplaySafety replaySafety;

        private Builder(StoreRef store, String method, String path) {
            this.store = store;
            this.method = method;
            this.path = path;
        }

        public Builder operation(String operation) {
            this.operation = operation;
            return this;
        }

        /** Adds a query parameter; a null value adds nothing. */
        public Builder query(String name, Object value) {
            if (value != null) {
                query.computeIfAbsent(name, key -> new ArrayList<>()).add(value.toString());
            }
            return this;
        }

        public Builder header(String name, String value) {
            headers.put(name, value);
            return this;
        }

        public Builder body(Object body) {
            this.body = body;
            return this;
        }

        /** Without it {@code GET} and {@code HEAD} are safe to send again and every other method is not. */
        public Builder replaySafety(ReplaySafety replaySafety) {
            this.replaySafety = replaySafety;
            return this;
        }

        public RestCall build() {
            return new RestCall(store, operation != null ? operation : method + " " + path, method, path,
                query, headers, body, replaySafety != null ? replaySafety : ReplaySafety.ofHttpMethod(method));
        }
    }
}
