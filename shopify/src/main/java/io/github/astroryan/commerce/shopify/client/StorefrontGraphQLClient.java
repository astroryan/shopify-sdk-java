package io.github.astroryan.commerce.shopify.client;

import io.github.astroryan.commerce.shopify.client.graphql.GraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.config.ShopifyAuthContext;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.Map;

/**
 * GraphQL client for Shopify Storefront API.
 * Uses Storefront Access Token for authentication.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StorefrontGraphQLClient {

    private final GraphQLClient graphQLClient;
    private final ShopifyAuthContext context;

    /**
     * Executes a GraphQL query against the Storefront API.
     *
     * @param shop the shop domain
     * @param storefrontAccessToken the Storefront API access token
     * @param query the GraphQL query
     * @param variables the query variables
     * @return the GraphQL response
     */
    public Mono<GraphQLResponse> query(String shop, String storefrontAccessToken, String query, Map<String, Object> variables) {
        String url = buildStorefrontApiUrl(shop);
        return graphQLClient.execute(url, storefrontAccessToken, query, variables, true);
    }

    /**
     * Executes a GraphQL mutation against the Storefront API.
     *
     * @param shop the shop domain
     * @param storefrontAccessToken the Storefront API access token
     * @param mutation the GraphQL mutation
     * @param variables the mutation variables
     * @return the GraphQL response
     */
    public Mono<GraphQLResponse> mutate(String shop, String storefrontAccessToken, String mutation, Map<String, Object> variables) {
        return query(shop, storefrontAccessToken, mutation, variables);
    }

    private String buildStorefrontApiUrl(String shop) {
        ApiVersion apiVersion = context.getApiVersion() != null ? context.getApiVersion() : ApiVersion.LATEST;
        String protocol = isTestEnvironment() ? "http" : "https";
        return String.format("%s://%s/api/%s/graphql.json", protocol, shop, apiVersion.getVersion());
    }

    // The same switch as HttpClientConfig and RestClientImpl, so that tests can point this client at a mock server
    private boolean isTestEnvironment() {
        String activeProfiles = System.getProperty("spring.profiles.active", "");
        return activeProfiles.contains("test") ||
               "false".equals(System.getProperty("shopify.use-ssl")) ||
               System.getProperty("test.mode") != null;
    }
}
