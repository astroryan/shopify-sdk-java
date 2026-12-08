package com.shopify.sdk.client.graphql;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopify.sdk.config.ShopifyObjectMapper;
import com.shopify.sdk.client.HttpClientConfig;
import com.shopify.sdk.config.ShopifyAuthContext;
import com.shopify.sdk.exception.ShopifyGraphQLException;
import com.shopify.sdk.exception.ShopifyHttpException;
import com.shopify.sdk.model.common.ShopifyHeader;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;
import reactor.util.retry.Retry;

import java.time.Duration;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * GraphQL client for Shopify Admin and Storefront APIs.
 */
@Component
@RequiredArgsConstructor
public class GraphQLClient {

    private static final int MAX_RETRIES = 3;
    private static final Duration BASE_RETRY_DELAY = Duration.ofSeconds(1);
    private static final Duration MAX_RETRY_DELAY = Duration.ofSeconds(30);

    private final HttpClientConfig httpClientConfig;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Executes a GraphQL query against the Admin API.
     *
     * @param context the Shopify configuration context
     * @param shop the shop domain
     * @param accessToken the access token
     * @param request the GraphQL request
     * @return Mono of GraphQLResponse
     */
    public Mono<GraphQLResponse> executeAdminQuery(ShopifyAuthContext context, String shop, String accessToken, GraphQLRequest request) {
        WebClient webClient = httpClientConfig.createAdminApiClient(context, shop);
        return executeQuery(webClient, accessToken, request, true);
    }

    /**
     * Executes a GraphQL query against the Storefront API.
     *
     * @param context the Shopify configuration context
     * @param shop the shop domain
     * @param accessToken the storefront access token
     * @param request the GraphQL request
     * @return Mono of GraphQLResponse
     */
    public Mono<GraphQLResponse> executeStorefrontQuery(ShopifyAuthContext context, String shop, String accessToken, GraphQLRequest request) {
        WebClient webClient = httpClientConfig.createStorefrontApiClient(context, shop);
        return executeQuery(webClient, accessToken, request, false);
    }

    /**
     * Executes a GraphQL query with variables.
     *
     * @param context the Shopify configuration context
     * @param shop the shop domain
     * @param accessToken the access token
     * @param query the GraphQL query string
     * @param variables the query variables
     * @return Mono of GraphQLResponse
     */
    public Mono<GraphQLResponse> query(ShopifyAuthContext context, String shop, String accessToken, String query, Map<String, Object> variables) {
        GraphQLRequest request = GraphQLRequest.of(query, variables);
        return executeAdminQuery(context, shop, accessToken, request);
    }

    /**
     * Executes a simple GraphQL query without variables.
     *
     * @param context the Shopify configuration context
     * @param shop the shop domain
     * @param accessToken the access token
     * @param query the GraphQL query string
     * @return Mono of GraphQLResponse
     */
    public Mono<GraphQLResponse> query(ShopifyAuthContext context, String shop, String accessToken, String query) {
        return query(context, shop, accessToken, query, null);
    }

    private Mono<GraphQLResponse> executeQuery(WebClient webClient, String accessToken, GraphQLRequest request, boolean isAdminApi) {
        try {
            String requestBody = objectMapper.writeValueAsString(request);

            // Add appropriate access token header
            String headerName = isAdminApi ?
                ShopifyHeader.ACCESS_TOKEN.getHeaderName() :
                ShopifyHeader.STOREFRONT_PRIVATE_TOKEN.getHeaderName();

            return exchange(webClient
                .post()
                .uri("/graphql.json")
                .contentType(MediaType.APPLICATION_JSON)
                .header(headerName, accessToken)
                .bodyValue(requestBody));

        } catch (JsonProcessingException e) {
            return Mono.error(new ShopifyGraphQLException("Failed to serialize GraphQL request", null));
        }
    }

    private GraphQLResponse parseResponse(String responseBody) {
        try {
            return objectMapper.readValue(responseBody, GraphQLResponse.class);
        } catch (JsonProcessingException e) {
            throw new ShopifyGraphQLException("Failed to parse GraphQL response: " + e.getMessage(), null);
        }
    }

    private Mono<GraphQLResponse> validateResponse(GraphQLResponse response) {
        if (response.hasErrors()) {
            ShopifyGraphQLException exception = new ShopifyGraphQLException(
                response.getErrors().stream()
                    .map(GraphQLResponse.GraphQLError::getMessage)
                    .collect(Collectors.joining(", ")),
                convertErrors(response.getErrors())
            );
            // Shopify reports an empty cost bucket as an error with code THROTTLED in a 200 response
            if (isThrottled(response)) {
                return Mono.error(new ThrottledException(throttleDelay(response), exception));
            }
            return Mono.error(exception);
        }
        return Mono.just(response);
    }

    /**
     * Executes a GraphQL query with explicit URL and isStorefront flag.
     * Used by StorefrontGraphQLClient.
     *
     * @param url the full GraphQL endpoint URL
     * @param accessToken the access token
     * @param query the GraphQL query string
     * @param variables the query variables
     * @param isStorefront whether this is a Storefront API request
     * @return Mono of GraphQLResponse
     */
    public Mono<GraphQLResponse> execute(String url, String accessToken, String query, Map<String, Object> variables, boolean isStorefront) {
        GraphQLRequest request = GraphQLRequest.of(query, variables);

        try {
            String requestBody = objectMapper.writeValueAsString(request);

            String headerName = isStorefront ?
                    ShopifyHeader.STOREFRONT_PRIVATE_TOKEN.getHeaderName() :
                    ShopifyHeader.ACCESS_TOKEN.getHeaderName();

            // The shared client: its connection pool and timeouts apply to these requests too
            return exchange(httpClientConfig.getWebClient()
                .post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header(headerName, accessToken)
                .bodyValue(requestBody));

        } catch (JsonProcessingException e) {
            return Mono.error(new ShopifyGraphQLException("Failed to serialize GraphQL request", null));
        }
    }

    private Mono<GraphQLResponse> exchange(WebClient.RequestHeadersSpec<?> requestSpec) {
        return requestSpec
            .retrieve()
            .onStatus(status -> status.value() == 429, response ->
                Mono.error(new ShopifyHttpException(429, "Rate limited", null,
                    response.headers().asHttpHeaders().toSingleValueMap())))
            .onStatus(status -> status.is5xxServerError(), response ->
                Mono.error(new ShopifyHttpException(response.statusCode().value(), "Server error")))
            .bodyToMono(String.class)
            .map(this::parseResponse)
            .flatMap(this::validateResponse)
            .retryWhen(Retry.from(signals -> signals.flatMap(signal -> {
                Throwable failure = signal.failure();
                if (signal.totalRetries() >= MAX_RETRIES || !shouldRetry(failure)) {
                    return Mono.<Long>error(failure);
                }
                return Mono.delay(retryDelay(failure, signal.totalRetries()));
            })))
            // Callers see the GraphQL error itself when the retries for a throttled request run out
            .onErrorMap(ThrottledException.class, Throwable::getCause);
    }

    private boolean shouldRetry(Throwable throwable) {
        if (throwable instanceof ThrottledException) {
            return true;
        }
        if (throwable instanceof ShopifyHttpException) {
            ShopifyHttpException httpEx = (ShopifyHttpException) throwable;
            return httpEx.isRateLimited() || httpEx.isServerError();
        }
        if (throwable instanceof WebClientResponseException) {
            WebClientResponseException webEx = (WebClientResponseException) throwable;
            int status = webEx.getStatusCode().value();
            return status == 429 || (status >= 500 && status < 600);
        }
        return false;
    }

    // Waits as long as Shopify asks (cost bucket refill or Retry-After), otherwise backs off exponentially
    private Duration retryDelay(Throwable failure, long retries) {
        Duration delay = null;
        if (failure instanceof ThrottledException) {
            delay = ((ThrottledException) failure).delay;
        } else if (failure instanceof ShopifyHttpException && ((ShopifyHttpException) failure).getHeaders() != null) {
            delay = retryAfter(((ShopifyHttpException) failure).getHeaders());
        }
        if (delay == null) {
            delay = BASE_RETRY_DELAY.multipliedBy(1L << Math.min(retries, 5));
        }
        return delay.compareTo(MAX_RETRY_DELAY) > 0 ? MAX_RETRY_DELAY : delay;
    }

    private Duration retryAfter(Map<String, String> headers) {
        for (Map.Entry<String, String> header : headers.entrySet()) {
            if ("Retry-After".equalsIgnoreCase(header.getKey())) {
                try {
                    // Seconds, sent as a decimal such as "2.0"
                    return Duration.ofMillis((long) (Double.parseDouble(header.getValue().trim()) * 1000));
                } catch (NumberFormatException e) {
                    return null;
                }
            }
        }
        return null;
    }

    private boolean isThrottled(GraphQLResponse response) {
        return response.getErrors().stream()
            .anyMatch(error -> error.getExtensions() != null && "THROTTLED".equals(error.getExtensions().get("code")));
    }

    // Time until the bucket holds the requested cost again, from extensions.cost
    private Duration throttleDelay(GraphQLResponse response) {
        if (response.getExtensions() != null && response.getExtensions().get("cost") instanceof Map<?, ?> cost
                && cost.get("requestedQueryCost") instanceof Number requested
                && cost.get("throttleStatus") instanceof Map<?, ?> status
                && status.get("currentlyAvailable") instanceof Number available
                && status.get("restoreRate") instanceof Number restoreRate
                && restoreRate.doubleValue() > 0) {
            double seconds = (requested.doubleValue() - available.doubleValue()) / restoreRate.doubleValue();
            if (seconds > 0) {
                return Duration.ofMillis((long) Math.ceil(seconds * 1000));
            }
        }
        return BASE_RETRY_DELAY;
    }

    private java.util.List<ShopifyGraphQLException.GraphQLError> convertErrors(java.util.List<GraphQLResponse.GraphQLError> errors) {
        return errors.stream()
            .map(error -> new ShopifyGraphQLException.GraphQLError(
                error.getMessage(),
                error.getLocations() != null ?
                    error.getLocations().stream()
                        .map(loc -> new ShopifyGraphQLException.GraphQLError.Location(loc.getLine(), loc.getColumn()))
                        .collect(Collectors.toList()) : null,
                error.getPath(),
                error.getExtensions() != null ? error.getExtensions().toString() : null
            ))
            .collect(Collectors.toList());
    }

    private static final class ThrottledException extends RuntimeException {
        private final Duration delay;

        private ThrottledException(Duration delay, ShopifyGraphQLException cause) {
            super(cause);
            this.delay = delay;
        }
    }
}
