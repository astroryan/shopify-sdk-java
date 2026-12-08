package io.github.astroryan.commerce.shopify.client.graphql;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.Platform;
import io.github.astroryan.commerce.StoreRef;
import io.github.astroryan.commerce.error.CommerceException;
import io.github.astroryan.commerce.error.ErrorKind;
import io.github.astroryan.commerce.http.ApiCallExecutor;
import io.github.astroryan.commerce.http.ErrorDecoder;
import io.github.astroryan.commerce.http.GraphQlCall;
import io.github.astroryan.commerce.http.GraphQlInvoker;
import io.github.astroryan.commerce.http.GraphQlResult;
import io.github.astroryan.commerce.http.HttpResult;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.HttpClientConfig;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import io.github.astroryan.commerce.shopify.exception.ShopifyHttpException;
import io.github.astroryan.commerce.shopify.model.common.ShopifyHeader;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * GraphQL client for Shopify Admin and Storefront APIs.
 *
 * A request that Shopify did not process (HTTP 429, GraphQL error THROTTLED) is sent again, up to
 * three times. After an HTTP 5xx, which leaves open whether Shopify processed the request, only a
 * query or a mutation with an idempotency key is sent again; any other mutation fails at once, so
 * that it cannot be applied twice.
 *
 * The requests run through the pipeline of the core ({@link GraphQlInvoker}); this class keeps the
 * method signatures and the exception types the Shopify services are written against.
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
        return exchange(httpClientConfig.buildAdminApiUrl(context, shop) + "/graphql.json",
            contextHeaders(context, ShopifyHeader.ACCESS_TOKEN, accessToken), request);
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
        return exchange(httpClientConfig.buildStorefrontApiUrl(context, shop) + "/graphql.json",
            contextHeaders(context, ShopifyHeader.STOREFRONT_PRIVATE_TOKEN, accessToken), request);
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
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("User-Agent", httpClientConfig.getUserAgent());
        headers.put((isStorefront ? ShopifyHeader.STOREFRONT_PRIVATE_TOKEN : ShopifyHeader.ACCESS_TOKEN).getHeaderName(), accessToken);
        return exchange(url, headers, GraphQLRequest.of(query, variables));
    }

    private Map<String, String> contextHeaders(ShopifyAuthContext context, ShopifyHeader tokenHeader, String accessToken) {
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("User-Agent", httpClientConfig.buildUserAgent(context));
        headers.put(ShopifyHeader.API_VERSION.getHeaderName(), context.getApiVersion().getVersion());
        headers.put(tokenHeader.getHeaderName(), accessToken);
        return headers;
    }

    // Whether the request may be sent again after a 5xx is read from its document by the core invoker
    private Mono<GraphQLResponse> exchange(String url, Map<String, String> headers, GraphQLRequest request) {
        return Mono.defer(() -> {
            URI endpoint = URI.create(url);
            ApiCallExecutor executor = ApiCallExecutor.builder()
                .transport(httpClientConfig.getTransport())
                .authorizer((call, token) -> {
                    for (Map.Entry<String, String> header : headers.entrySet()) {
                        call = call.withHeader(header.getKey(), header.getValue());
                    }
                    return call;
                })
                .errorDecoder(this::decode)
                .build();
            GraphQlInvoker invoker = new GraphQlInvoker(executor, objectMapper, store -> endpoint);
            StoreRef store = StoreRef.of(Platform.SHOPIFY, endpoint.getHost());

            return invoker.invoke(new GraphQlCall(store, "graphql", request.getQuery(), request.getVariables(),
                    request.getOperationName(), null))
                .map(this::toResponse)
                .onErrorMap(CommerceException.class, this::toShopifyException);
        });
    }

    // Shopify answers GraphQL errors with status 200. THROTTLED means the request was not processed.
    private CommerceException decode(StoreRef store, HttpResult result) {
        if (result.status() >= 400) {
            return ErrorDecoder.fromStatus(store, result).build();
        }
        GraphQLResponse response;
        try {
            response = objectMapper.readValue(result.body(), GraphQLResponse.class);
        } catch (java.io.IOException e) {
            return CommerceException.builder(ErrorKind.SERVER, "Failed to parse GraphQL response: " + e.getMessage())
                .store(store).httpStatus(result.status()).rawBody(result.bodyText()).build();
        }
        if (response == null || !response.hasErrors()) {
            return null;
        }
        boolean throttled = GraphQLRetryPolicy.isThrottled(response);
        return CommerceException.builder(throttled ? ErrorKind.RATE_LIMITED : ErrorKind.VALIDATION, "GraphQL errors")
            .store(store).httpStatus(result.status()).rawBody(result.bodyText())
            .retryAfter(throttled ? GraphQLRetryPolicy.throttleDelay(response) : null)
            .build();
    }

    private GraphQLResponse toResponse(GraphQlResult result) {
        return new GraphQLResponse(
            result.data(),
            result.errors() == null ? null
                : objectMapper.convertValue(result.errors(), new TypeReference<List<GraphQLResponse.GraphQLError>>() { }),
            result.extensions() == null ? null
                : objectMapper.convertValue(result.extensions(), new TypeReference<Map<String, Object>>() { }));
    }

    // The exception types the services and their callers know
    private Throwable toShopifyException(CommerceException failure) {
        int status = failure.httpStatus();
        if (status == 0) {
            return failure;
        }
        if (status == 429) {
            return new ShopifyHttpException(429, "Rate limited", failure.rawBody());
        }
        if (status >= 500) {
            return new ShopifyHttpException(status, "Server error");
        }
        if (status >= 400) {
            return WebClientResponseException.create(status, "", new HttpHeaders(),
                failure.rawBody() != null ? failure.rawBody().getBytes(StandardCharsets.UTF_8) : new byte[0],
                StandardCharsets.UTF_8);
        }
        // Callers see the GraphQL error itself, also when the retries for a throttled request run out
        try {
            GraphQLResponse response = objectMapper.readValue(failure.rawBody(), GraphQLResponse.class);
            if (response != null && response.hasErrors()) {
                return new ShopifyGraphQLException(
                    response.getErrors().stream()
                        .map(GraphQLResponse.GraphQLError::getMessage)
                        .collect(Collectors.joining(", ")),
                    convertErrors(response.getErrors()));
            }
        } catch (JsonProcessingException | RuntimeException e) {
            // Not a GraphQL error body: reported below
        }
        return new ShopifyGraphQLException(failure.getMessage(), null);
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
