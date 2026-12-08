package io.github.astroryan.commerce.shopify.client;

import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.http.ReplaySafety;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.exception.ShopifyHttpException;
import io.github.astroryan.commerce.shopify.model.common.LogSeverity;
import io.github.astroryan.commerce.shopify.model.common.ShopifyHeader;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Base HTTP client service for making requests to Shopify APIs.
 *
 * Requests run through the core pipeline. A request that Shopify throttled (HTTP 429) is sent
 * again; after an HTTP 5xx only a GET is, because a write may have been processed.
 */
@Service
@RequiredArgsConstructor
public class HttpClientService {

    private final HttpClientConfig httpClientConfig;

    /**
     * Executes an HTTP request and returns the response.
     *
     * @param context the Shopify configuration context
     * @param request the HTTP request to execute
     * @return Mono of ShopifyHttpResponse
     */
    public Mono<ShopifyHttpResponse> execute(ShopifyAuthContext context, ShopifyHttpRequest request) {
        return Mono.defer(() -> {
            UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromUriString(request.getUrl());
            if (request.getQueryParams() != null) {
                request.getQueryParams().forEach((key, value) -> uriBuilder.queryParam(key, value));
            }
            URI uri = uriBuilder.build().toUri();

            Map<String, List<String>> headers = new LinkedHashMap<>();
            headers.put("User-Agent", List.of(httpClientConfig.buildUserAgent(context)));
            headers.put(ShopifyHeader.API_VERSION.getHeaderName(), List.of(context.getApiVersion().getVersion()));
            if (request.getBody() != null) {
                headers.put("Content-Type", List.of("application/json"));
            }
            if (request.getHeaders() != null) {
                request.getHeaders().forEach((name, value) -> headers.put(name, List.of(value)));
            }
            byte[] body = request.getBody() != null ? request.getBody().getBytes(StandardCharsets.UTF_8) : null;
            String method = request.getMethod().name();

            ApiCallExecutor executor = ApiCallExecutor.builder()
                .transport(httpClientConfig.getTransport())
                .authorizer((call, token) -> call)
                .build();
            StoreRef store = StoreRef.of(Platform.SHOPIFY, uri.getHost() != null ? uri.getHost() : request.getUrl());

            return executor.execute(store, method + " " + uri.getPath(), new HttpCall(method, uri, headers, body),
                    ReplaySafety.ofHttpMethod(method))
                .map(HttpClientService::toResponse)
                .onErrorMap(CommerceException.class, HttpClientService::toHttpException);
        })
            .doOnSuccess(response -> logResponse(context, request, response))
            .doOnError(error -> logError(context, request, error));
    }

    private static ShopifyHttpResponse toResponse(HttpResult result) {
        Map<String, String> headers = new HashMap<>();
        result.headers().forEach((key, values) -> {
            if (!values.isEmpty()) {
                headers.put(key, values.get(0));
            }
        });
        return new ShopifyHttpResponse(HttpStatus.resolve(result.status()), headers, result.bodyText());
    }

    private static Throwable toHttpException(CommerceException failure) {
        if (failure.httpStatus() == 0) {
            // No response: the connection failure or timeout itself, as before
            return failure.getCause() != null ? failure.getCause() : failure;
        }
        return new ShopifyHttpException(failure.httpStatus(), failure.getMessage(), failure.rawBody(), new HashMap<>());
    }

    private void logResponse(ShopifyAuthContext context, ShopifyHttpRequest request, ShopifyHttpResponse response) {
        if (context.isLogHttpRequests() && context.getLogFunction() != null) {
            String message = String.format(
                "HTTP %s %s -> %d %s",
                request.getMethod(),
                request.getUrl(),
                response.getStatusCode(),
                response.getStatus().getReasonPhrase()
            );
            context.getLogFunction().log(LogSeverity.DEBUG, message);
        }
    }

    private void logError(ShopifyAuthContext context, ShopifyHttpRequest request, Throwable error) {
        if (context.getLogFunction() != null) {
            String message = String.format(
                "HTTP %s %s failed: %s",
                request.getMethod(),
                request.getUrl(),
                error.getMessage()
            );
            context.getLogFunction().log(LogSeverity.ERROR, message);
        }
    }
}
