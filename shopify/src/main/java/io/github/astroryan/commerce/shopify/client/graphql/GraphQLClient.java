package io.github.astroryan.commerce.shopify.client.graphql;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.HttpClientConfig;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import io.github.astroryan.commerce.shopify.exception.ShopifyHttpException;
import io.github.astroryan.commerce.shopify.model.common.ShopifyHeader;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;
import java.util.stream.Collectors;

/**
 * GraphQL client for Shopify Admin and Storefront APIs.
 *
 * A request that Shopify did not process (HTTP 429, GraphQL error THROTTLED) is sent again, up to
 * three times. After an HTTP 5xx, which leaves open whether Shopify processed the request, only a
 * query or a mutation with an idempotency key is sent again; any other mutation fails at once, so
 * that it cannot be applied twice.
 */
@Component
@RequiredArgsConstructor
public class GraphQLClient {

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
                .bodyValue(requestBody), GraphQLOperationInspector.isReplaySafe(request));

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
            if (GraphQLRetryPolicy.isThrottled(response)) {
                return Mono.error(new GraphQLRetryPolicy.ThrottledException(GraphQLRetryPolicy.throttleDelay(response), exception));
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
                .bodyValue(requestBody), GraphQLOperationInspector.isReplaySafe(request));

        } catch (JsonProcessingException e) {
            return Mono.error(new ShopifyGraphQLException("Failed to serialize GraphQL request", null));
        }
    }

    // replaySafe: whether the request may be sent again when it is unknown whether Shopify processed it
    private Mono<GraphQLResponse> exchange(WebClient.RequestHeadersSpec<?> requestSpec, boolean replaySafe) {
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
            .retryWhen(GraphQLRetryPolicy.retrySpec(replaySafe))
            // Callers see the GraphQL error itself when the retries for a throttled request run out
            .onErrorMap(GraphQLRetryPolicy.ThrottledException.class, Throwable::getCause);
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
}
