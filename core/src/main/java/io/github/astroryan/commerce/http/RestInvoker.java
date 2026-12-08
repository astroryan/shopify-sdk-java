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
import java.util.function.Function;

/**
 * What generated REST clients call: turns a {@link RestCall} into an HTTP request with a JSON
 * body, runs it through the {@link ApiCallExecutor} and reads the response into the given type.
 */
public final class RestInvoker {

    private final ApiCallExecutor executor;
    private final ObjectMapper mapper;
    private final Function<StoreRef, String> baseUrl;

    /**
     * @param baseUrl the URL every path of a store is appended to, without a trailing slash,
     *                for example {@code https://acme.myshopify.com/admin/api/2026-10}
     */
    public RestInvoker(ApiCallExecutor executor, ObjectMapper mapper, Function<StoreRef, String> baseUrl) {
        this.executor = Objects.requireNonNull(executor, "executor");
        this.mapper = Objects.requireNonNull(mapper, "mapper");
        this.baseUrl = Objects.requireNonNull(baseUrl, "baseUrl");
    }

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
                        .store(call.store()).cause(e).build());
                }
            }
            if (call.headers() != null) {
                call.headers().forEach((name, value) -> headers.put(name, List.of(value)));
            }
            HttpCall request = new HttpCall(call.method(), uri(call), headers, body);

            return executor.execute(call.store(), call.operation(), request, call.replaySafety())
                .map(result -> new RestResponse<>(result.status(), result.headers(), read(call, result, type)));
        });
    }

    private URI uri(RestCall call) {
        StringBuilder url = new StringBuilder(baseUrl.apply(call.store())).append(call.path());
        if (call.query() != null && !call.query().isEmpty()) {
            StringJoiner query = new StringJoiner("&");
            call.query().forEach((name, values) -> values.forEach(value ->
                query.add(encode(name) + "=" + encode(value))));
            url.append(call.path().contains("?") ? '&' : '?').append(query);
        }
        return URI.create(url.toString());
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private <T> T read(RestCall call, HttpResult result, TypeReference<T> type) {
        if (result.body().length == 0) {
            return null;
        }
        try {
            return mapper.readValue(result.body(), type);
        } catch (IOException e) {
            throw CommerceException
                .builder(ErrorKind.SERVER, "The response of " + call.operation() + " cannot be read: " + e.getMessage())
                .store(call.store()).httpStatus(result.status()).rawBody(result.bodyText()).cause(e).build();
        }
    }
}
