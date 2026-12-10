package io.github.astroryan.commerce.http;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Stand-in for the core type. Generated code uses {@link #builder(String, String)} and the eight builder
 * methods; the accessors exist for the invoker of the tests.
 */
public final class RestCall {

    private final String method;
    private final String pathTemplate;
    private final String operation;
    private final ReplaySafety replaySafety;
    private final Map<String, String> pathParams;
    private final List<Map.Entry<String, String>> queryParams;
    private final Map<String, String> headers;
    private final Object body;

    private RestCall(Builder builder) {
        this.method = builder.method;
        this.pathTemplate = builder.pathTemplate;
        this.operation = builder.operation;
        this.replaySafety = builder.replaySafety;
        this.pathParams = builder.pathParams;
        this.queryParams = builder.queryParams;
        this.headers = builder.headers;
        this.body = builder.body;
    }

    /**
     * @param method       upper case, for example {@code GET}
     * @param pathTemplate as in the specification, for example {@code /products/{product_id}.json}
     */
    public static Builder builder(String method, String pathTemplate) {
        return new Builder(method, pathTemplate);
    }

    public String method() {
        return method;
    }

    public String pathTemplate() {
        return pathTemplate;
    }

    public String operation() {
        return operation;
    }

    public ReplaySafety replaySafety() {
        return replaySafety;
    }

    public Map<String, String> pathParams() {
        return pathParams;
    }

    public List<Map.Entry<String, String>> queryParams() {
        return queryParams;
    }

    public Map<String, String> headers() {
        return headers;
    }

    public Object body() {
        return body;
    }

    public static final class Builder {

        private final String method;
        private final String pathTemplate;
        private String operation;
        private ReplaySafety replaySafety;
        private final Map<String, String> pathParams = new LinkedHashMap<>();
        private final List<Map.Entry<String, String>> queryParams = new ArrayList<>();
        private final Map<String, String> headers = new LinkedHashMap<>();
        private Object body;

        private Builder(String method, String pathTemplate) {
            this.method = method;
            this.pathTemplate = pathTemplate;
        }

        /** The operationId of the specification, for listeners and logs. */
        public Builder operation(String operation) {
            this.operation = operation;
            return this;
        }

        public Builder replaySafety(ReplaySafety replaySafety) {
            this.replaySafety = replaySafety;
            return this;
        }

        /** The value is written with {@code String.valueOf} and percent-encoded by the invoker. */
        public Builder pathParam(String name, Object value) {
            pathParams.put(name, String.valueOf(value));
            return this;
        }

        /** A null value adds nothing. Calling it again with the same name adds a second value. */
        public Builder queryParam(String name, Object value) {
            if (value != null) {
                queryParams.add(Map.entry(name, String.valueOf(value)));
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

        /** The object the invoker writes as JSON with the SDK's mapper; null for no body. */
        public Builder body(Object body) {
            this.body = body;
            return this;
        }

        public RestCall build() {
            return new RestCall(this);
        }
    }
}
