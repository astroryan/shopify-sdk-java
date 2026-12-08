package io.github.astroryan.commerce.shopify.client.rest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.client.HttpClientConfig;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;

/**
 * Implementation of RestClient for making REST API calls to Shopify.
 */
@Slf4j
@Component
public class RestClientImpl implements RestClient {

    private static final int MAX_RATE_LIMIT_RETRIES = 3;
    private static final Duration DEFAULT_RETRY_AFTER = Duration.ofSeconds(1);
    private static final Duration MAX_RETRY_AFTER = Duration.ofSeconds(30);

    private final HttpClientConfig httpClientConfig;
    private final ObjectMapper objectMapper;
    private final ShopifyAuthContext context;

    @Autowired
    public RestClientImpl(HttpClientConfig httpClientConfig, @ShopifyObjectMapper ObjectMapper objectMapper, ShopifyAuthContext context) {
        this.httpClientConfig = httpClientConfig;
        this.objectMapper = objectMapper;
        this.context = context;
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

        return exchange(httpClientConfig.getWebClient()
            .get()
            .uri(uriBuilder.build().toUri())
            .header("X-Shopify-Access-Token", accessToken)
            .header("User-Agent", httpClientConfig.getUserAgent())
            .accept(MediaType.APPLICATION_JSON))
            .doOnError(error -> log.error("GET request failed for endpoint: {}", endpoint, error))
            .onErrorMap(this::mapToShopifyApiException);
    }

    @Override
    public Mono<JsonNode> post(String shop, String accessToken, String endpoint, Object body) {
        String url = buildShopifyUrl(shop, endpoint);

        return exchange(httpClientConfig.getWebClient()
            .post()
            .uri(url)
            .header("X-Shopify-Access-Token", accessToken)
            .header("User-Agent", httpClientConfig.getUserAgent())
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .bodyValue(body != null ? body : "{}"))
            .doOnError(error -> log.error("POST request failed for endpoint: {}", endpoint, error))
            .onErrorMap(this::mapToShopifyApiException);
    }

    @Override
    public Mono<JsonNode> put(String shop, String accessToken, String endpoint, Object body) {
        String url = buildShopifyUrl(shop, endpoint);

        return exchange(httpClientConfig.getWebClient()
            .put()
            .uri(url)
            .header("X-Shopify-Access-Token", accessToken)
            .header("User-Agent", httpClientConfig.getUserAgent())
            .contentType(MediaType.APPLICATION_JSON)
            .accept(MediaType.APPLICATION_JSON)
            .bodyValue(body != null ? body : "{}"))
            .doOnError(error -> log.error("PUT request failed for endpoint: {}", endpoint, error))
            .onErrorMap(this::mapToShopifyApiException);
    }

    @Override
    public Mono<JsonNode> delete(String shop, String accessToken, String endpoint) {
        String url = buildShopifyUrl(shop, endpoint);

        return exchange(httpClientConfig.getWebClient()
            .delete()
            .uri(url)
            .header("X-Shopify-Access-Token", accessToken)
            .header("User-Agent", httpClientConfig.getUserAgent())
            .accept(MediaType.APPLICATION_JSON))
            .doOnError(error -> log.error("DELETE request failed for endpoint: {}", endpoint, error))
            .onErrorMap(this::mapToShopifyApiException);
    }

    private Mono<JsonNode> exchange(WebClient.RequestHeadersSpec<?> requestSpec) {
        return requestSpec
            .retrieve()
            .bodyToMono(String.class)
            .map(this::parseResponse)
            .retryWhen(rateLimitRetry());
    }

    // A 429 means the request was not processed: wait as long as Retry-After says and send it again.
    // Nothing else is retried, for reads and writes alike: after a 5xx, a timeout or a broken
    // connection it is unknown whether Shopify processed the request.
    static Retry rateLimitRetry() {
        return Retry.from(signals -> signals.flatMap(signal -> {
            Throwable failure = signal.failure();
            if (signal.totalRetries() >= MAX_RATE_LIMIT_RETRIES
                    || !(failure instanceof WebClientResponseException.TooManyRequests)) {
                return Mono.<Long>error(failure);
            }
            return Mono.delay(retryAfter((WebClientResponseException) failure));
        }));
    }

    private static Duration retryAfter(WebClientResponseException response) {
        String retryAfter = response.getHeaders().getFirst("Retry-After");
        if (retryAfter == null) {
            return DEFAULT_RETRY_AFTER;
        }
        try {
            // Seconds, sent as a decimal such as "2.0"
            Duration delay = Duration.ofMillis((long) (Double.parseDouble(retryAfter.trim()) * 1000));
            return delay.compareTo(MAX_RETRY_AFTER) > 0 ? MAX_RETRY_AFTER : delay;
        } catch (NumberFormatException e) {
            return DEFAULT_RETRY_AFTER;
        }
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
