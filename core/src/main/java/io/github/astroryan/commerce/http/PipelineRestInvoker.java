package io.github.astroryan.commerce.http;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import reactor.core.publisher.Mono;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.StringJoiner;

/**
 * Turns a {@link RestCall} into an HTTP request with a JSON body, runs it through the
 * {@link ApiCallExecutor} and reads the response into the given type.
 */
final class PipelineRestInvoker implements RestInvoker {

    private final ApiCallExecutor executor;
    private final ObjectMapper mapper;
    private final StoreRef store;
    private final String baseUrl;

    PipelineRestInvoker(ApiCallExecutor executor, ObjectMapper mapper, StoreRef store, String baseUrl) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.store = Objects.requireNonNull(store, "store");
        this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl");
    }

    @Override
    public <T> Mono<RestResponse<T>> invoke(RestCall call, TypeReference<T> type) {
        return Mono.defer(() -> {
            Map<String, List<String>> headers = new LinkedHashMap<>();
            headers.put("Accept", List.of("application/json"));
            byte[] body = null;
            if (call.body() != null) {
                headers.put("Content-Type", List.of("application/json"));
                try {
                    body = mapper.writeValueAsBytes(call.body());
                } catch (JsonProcessingException e) {
                    return Mono.error(CommerceException
                        .builder(ErrorKind.VALIDATION, "The request body of " + call.operation() + " cannot be written as JSON")
                        .store(store).cause(e).build());
                }
            }
            call.headers().forEach((name, value) -> headers.put(name, List.of(value)));
            HttpCall request = new HttpCall(call.method(), uri(call), headers, body);

            return executor.execute(store, call.operation(), request, call.replaySafety())
                .map(result -> new RestResponse<>(result.status(), result.headers(), read(call, result, type)));
        });
    }

    private URI uri(RestCall call) {
        String path = call.pathTemplate();
        for (Map.Entry<String, String> parameter : call.pathParams().entrySet()) {
            path = path.replace("{" + parameter.getKey() + "}", encode(parameter.getValue()));
        }
        if (path.indexOf('{') >= 0) {
            throw new IllegalArgumentException(call.operation() + ": a path parameter of "
                + call.pathTemplate() + " has no value");
        }
        StringBuilder url = new StringBuilder(baseUrl).append(path);
        if (!call.queryParams().isEmpty()) {
            StringJoiner query = new StringJoiner("&");
            call.queryParams().forEach((name, values) -> values.forEach(value ->
                query.add(encode(name) + "=" + encode(value))));
            url.append(path.contains("?") ? '&' : '?').append(query);
        }
        return URI.create(url.toString());
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private <T> T read(RestCall call, HttpResult result, TypeReference<T> type) {
        if (result.body().length == 0 || type.getType() == Void.class) {
            return null;
        }
        try {
            return mapper.readValue(result.body(), type);
        } catch (IOException e) {
            throw CommerceException
                .builder(ErrorKind.SERVER, "The response of " + call.operation() + " cannot be read: " + e.getMessage())
                .store(store).httpStatus(result.status()).rawBody(result.bodyText()).cause(e).build();
        }
    }
}
