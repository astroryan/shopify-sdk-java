package io.github.astroryan.commerce.shopify.service.market;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.market.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify markets.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarketService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Market> getMarket(String shop, String accessToken, String marketId) {
        String query = """
            query getMarket($id: ID!) {
                market(id: $id) {
                    id
                    name
                    handle
                    enabled
                    primary
                    status
                    currencySettings { baseCurrency { currencyCode currencyName } localCurrencies }
                    webPresence { id defaultLocale { locale name primary published } alternateLocales { locale name primary published } subfolderSuffix domain { id host url } }
                    webPresences(first: 10) { edges { node { id defaultLocale { locale name primary published } alternateLocales { locale name primary published } subfolderSuffix domain { id host url } } } }
                    regions(first: 50) { nodes { id name ... on MarketRegionCountry { code } } }
                    createdAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", marketId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> extractFromResponse(response, "market", Market.class));
    }

    public Mono<MarketConnection> getMarkets(String shop, String accessToken, Integer first, String after) {
        String query = """
            query getMarkets($first: Int!, $after: String) {
                markets(first: $first, after: $after) {
                    edges { node { id name handle enabled primary status createdAt } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first != null ? first : 10);
        if (after != null) variables.put("after", after);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> extractConnectionFromResponse(response, "markets", MarketConnection.class));
    }

    public Mono<Market> createMarket(String shop, String accessToken, String name, String handle) {
        String mutation = """
            mutation marketCreate($input: MarketCreateInput!) {
                marketCreate(input: $input) {
                    market { id name handle enabled primary status createdAt }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> input = new HashMap<>();
        input.put("name", name);
        if (handle != null) input.put("handle", handle);

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractFromMutationResponse(response, "marketCreate", "market", Market.class));
    }

    private <T> T extractFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) {
                return objectMapper.treeToValue(data.get(field), clazz);
            }
            return null;
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse " + field + " response", e);
        }
    }

    private <T> T extractConnectionFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field)) {
                return objectMapper.treeToValue(data.get(field), clazz);
            }
            return clazz.getDeclaredConstructor().newInstance();
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse " + field + " response", e);
        }
    }

    private <T> T extractFromMutationResponse(GraphQLResponse response, String mutation, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutation)) {
                JsonNode mutationNode = data.get(mutation);
                if (mutationNode.has("userErrors")) {
                    JsonNode userErrors = mutationNode.get("userErrors");
                    if (userErrors.isArray() && userErrors.size() > 0) {
                        throw new ShopifyApiException("Mutation failed: " + userErrors.toString());
                    }
                }
                if (mutationNode.has(field) && !mutationNode.get(field).isNull()) {
                    return objectMapper.treeToValue(mutationNode.get(field), clazz);
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse " + mutation + " response", e);
        }
    }
}
