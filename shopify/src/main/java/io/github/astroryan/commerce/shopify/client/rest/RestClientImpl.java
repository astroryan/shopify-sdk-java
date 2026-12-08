package io.github.astroryan.commerce.shopify.client.rest;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.HttpCall;
import io.github.astroryan.commerce.http.ReplaySafety;
import io.github.astroryan.commerce.shopify.client.HttpClientConfig;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Implementation of RestClient for making REST API calls to Shopify.
 *
 * The requests run through the pipeline of the core; this class keeps the method signatures and
 * the exception types the Shopify services are written against.
 */
@Slf4j
@Component
public class RestClientImpl implements RestClient {

    private final HttpClientConfig httpClientConfig;
    private final ObjectMapper objectMapper;
    private final ShopifyAuthContext context;
    private final ApiCallExecutor executor;

    @Autowired
    public RestClientImpl(HttpClientConfig httpClientConfig, @ShopifyObjectMapper ObjectMapper objectMapper, ShopifyAuthContext context) {
        this.httpClientConfig = httpClientConfig;
        this.objectMapper = objectMapper;
        this.context = context;
        // The access token is a header of each call, so the authorizer has nothing to add
        this.executor = ApiCallExecutor.builder()
            .transport(httpClientConfig.getTransport())
            .authorizer((call, token) -> call)
            .build();
    }

    /**
     * @deprecated Without a context the client cannot use the configured API version and
     *             falls back to {@link ApiVersion#LATEST}. Use
     *             {@link #RestClientImpl(HttpClientConfig, ObjectMapper, ShopifyAuthContext)}.
     */
    @Deprecated
    public RestClientImpl(HttpClientConfig httpClientConfig, ObjectMapper objectMapper) {
        this(httpClientConfig, objectMapper, null);
    }

    @Override
    public Mono<JsonNode> get(String shop, String accessToken, String endpoint, Map<String, Object> queryParams) {
        String url = buildShopifyUrl(shop, endpoint);

        UriComponentsBuilder uriBuilder = UriComponentsBuilder.fromHttpUrl(url);
        if (queryParams != null) {
            queryParams.forEach((key, value) -> {
                if (value != null) {
                    uriBuilder.queryParam(key, value);
                }
            });
        }

        return exchange("GET", uriBuilder.build().toUri(), accessToken, null, false)
            .doOnError(error -> log.error("GET request failed for endpoint: {}", endpoint, error))
            .onErrorMap(this::mapToShopifyApiException);
    }

    @Override
    public Mono<JsonNode> post(String shop, String accessToken, String endpoint, Object body) {
        String url = buildShopifyUrl(shop, endpoint);

        return exchange("POST", URI.create(url), accessToken, body, true)
            .doOnError(error -> log.error("POST request failed for endpoint: {}", endpoint, error))
            .onErrorMap(this::mapToShopifyApiException);
    }

    @Override
    public Mono<JsonNode> put(String shop, String accessToken, String endpoint, Object body) {
        String url = buildShopifyUrl(shop, endpoint);

        return exchange("PUT", URI.create(url), accessToken, body, true)
            .doOnError(error -> log.error("PUT request failed for endpoint: {}", endpoint, error))
            .onErrorMap(this::mapToShopifyApiException);
    }

    @Override
    public Mono<JsonNode> delete(String shop, String accessToken, String endpoint) {
        String url = buildShopifyUrl(shop, endpoint);

        return exchange("DELETE", URI.create(url), accessToken, null, false)
            .doOnError(error -> log.error("DELETE request failed for endpoint: {}", endpoint, error))
            .onErrorMap(this::mapToShopifyApiException);
    }

    // A 429 means the request was not processed: the core waits as long as Retry-After says and
    // sends it again. Nothing else is retried by this client, for reads and writes alike: every
    // call is marked as not safe to replay, which keeps what the Shopify services had so far.
    // (The core itself would also send a GET again after a 5xx.)
    private Mono<JsonNode> exchange(String method, URI uri, String accessToken, Object body, boolean hasBody) {
        return Mono.defer(() -> {
            Map<String, List<String>> headers = new LinkedHashMap<>();
            headers.put("X-Shopify-Access-Token", List.of(accessToken));
            headers.put("User-Agent", List.of(httpClientConfig.getUserAgent()));
            headers.put("Accept", List.of("application/json"));
            byte[] bytes = null;
            if (hasBody) {
                headers.put("Content-Type", List.of("application/json"));
                bytes = writeBody(body);
            }
            StoreRef store = StoreRef.of(Platform.SHOPIFY, uri.getHost());

            return executor.execute(store, method + " " + uri.getPath(), new HttpCall(method, uri, headers, bytes),
                    ReplaySafety.UNSAFE)
                // A response without a body completes empty, as it did before
                .flatMap(result -> result.body().length == 0
                    ? Mono.<JsonNode>empty() : Mono.just(parseResponse(result.bodyText())))
                .onErrorMap(CommerceException.class, RestClientImpl::toLegacyFailure);
        });
    }

    private byte[] writeBody(Object body) {
        if (body == null) {
            return "{}".getBytes(StandardCharsets.UTF_8);
        }
        if (body instanceof String text) {
            return text.getBytes(StandardCharsets.UTF_8);
        }
        try {
            return objectMapper.writeValueAsBytes(body);
        } catch (JsonProcessingException e) {
            throw new ShopifyApiException("Failed to serialize REST API request", e);
        }
    }

    // Callers of this client know a failed response as the WebClient exception of its status
    private static Throwable toLegacyFailure(CommerceException failure) {
        if (failure.httpStatus() == 0) {
            return failure.getCause() != null ? failure.getCause() : failure;
        }
        return WebClientResponseException.create(failure.httpStatus(), "", new HttpHeaders(),
            failure.rawBody() != null ? failure.rawBody().getBytes(StandardCharsets.UTF_8) : new byte[0],
            StandardCharsets.UTF_8);
    }

    private String buildShopifyUrl(String shop, String endpoint) {
        String protocol = isTestEnvironment() ? "http" : "https";
        String apiVersion = (context != null && context.getApiVersion() != null
            ? context.getApiVersion() : ApiVersion.LATEST).getVersion();

        // In test environment, shop is already the full host:port
        String baseUrl;
        if (isTestEnvironment() && shop.contains(":")) {
            baseUrl = String.format("%s://%s/admin/api/%s", protocol, shop, apiVersion);
        } else {
            baseUrl = String.format("%s://%s.myshopify.com/admin/api/%s",
                protocol, shop.replace(".myshopify.com", ""), apiVersion);
        }

        if (!endpoint.startsWith("/")) {
            endpoint = "/" + endpoint;
        }

        return baseUrl + endpoint;
    }

    private boolean isTestEnvironment() {
        // Check if we're in a test environment
        String activeProfiles = System.getProperty("spring.profiles.active", "");
        return activeProfiles.contains("test") ||
               "false".equals(System.getProperty("shopify.use-ssl")) ||
               System.getProperty("test.mode") != null;
    }

    private JsonNode parseResponse(String responseBody) {
        try {
            if (responseBody == null || responseBody.trim().isEmpty()) {
                return objectMapper.createObjectNode();
            }
            return objectMapper.readTree(responseBody);
        } catch (Exception e) {
            log.error("Failed to parse response body: {}", responseBody, e);
            throw new ShopifyApiException("Failed to parse REST API response", e);
        }
    }

    private Throwable mapToShopifyApiException(Throwable throwable) {
        if (throwable instanceof ShopifyApiException) {
            return throwable;
        }
        return new ShopifyApiException("REST API request failed", throwable);
    }
}
