package io.github.astroryan.commerce.synthetic;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.http.RestCall;
import io.github.astroryan.commerce.http.RestInvoker;
import io.github.astroryan.commerce.http.RestResponse;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The smallest invoker that sends a {@link RestCall} over HTTP. The real one is the core's call pipeline. */
final class HttpRestInvoker implements RestInvoker {

    final List<RestCall> calls = new ArrayList<>();

    private final String baseUrl;
    private final ObjectMapper mapper;
    private final HttpClient client = HttpClient.newHttpClient();

    HttpRestInvoker(String baseUrl, ObjectMapper mapper) {
        this.baseUrl = baseUrl;
        this.mapper = mapper;
    }

    @Override
    public <T> Mono<RestResponse<T>> invoke(RestCall call, TypeReference<T> type) {
        return Mono.fromCallable(() -> {
            calls.add(call);
            String path = call.pathTemplate();
            for (Map.Entry<String, String> parameter : call.pathParams().entrySet()) {
                path = path.replace("{" + parameter.getKey() + "}", encode(parameter.getValue()));
            }
            String query = call.queryParams().stream()
                    .map(parameter -> encode(parameter.getKey()) + "=" + encode(parameter.getValue()))
                    .collect(Collectors.joining("&"));
            HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(baseUrl + path + (query.isEmpty() ? "" : "?" + query)));
            call.headers().forEach(request::header);
            if (call.body() == null) {
                request.method(call.method(), HttpRequest.BodyPublishers.noBody());
            } else {
                request.header("Content-Type", "application/json");
                request.method(call.method(), HttpRequest.BodyPublishers.ofByteArray(mapper.writeValueAsBytes(call.body())));
            }
            HttpResponse<byte[]> response = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
            T body = response.body().length == 0 ? null : mapper.readValue(response.body(), type);
            return new RestResponse<>(response.statusCode(), response.headers().map(), body);
        });
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
