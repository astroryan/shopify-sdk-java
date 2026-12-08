package io.github.astroryan.commerce.shopify.service.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.model.storefront.search.PredictiveSearchResult;
import io.github.astroryan.commerce.shopify.model.storefront.search.SearchType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Storefront Search Service for predictive search operations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontSearchService {

    private final StorefrontGraphQLClient storefrontGraphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Perform a predictive search.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param query Search query
     * @param types Types to search (PRODUCT, COLLECTION, ARTICLE, PAGE, QUERY)
     * @param limit Limit per type
     * @return Predictive search result
     */
    public Mono<PredictiveSearchResult> predictiveSearch(String shop, String storefrontAccessToken,
                                                          String query, List<SearchType> types, int limit) {
        String typesParam = types.stream()
                .map(SearchType::name)
                .collect(Collectors.joining(", "));

        String graphqlQuery = """
            query predictiveSearch($query: String!, $limit: Int!) {
                predictiveSearch(query: $query, limit: $limit, types: [%s]) {
                    products {
                        id
                        title
                        handle
                        description
                        priceRange {
                            minVariantPrice {
                                amount
                                currencyCode
                            }
                            maxVariantPrice {
                                amount
                                currencyCode
                            }
                        }
                        featuredImage {
                            url
                            altText
                            width
                            height
                        }
                        availableForSale
                    }
                    collections {
                        id
                        title
                        handle
                        description
                        image {
                            url
                            altText
                        }
                    }
                    articles {
                        id
                        title
                        handle
                        excerpt
                        publishedAt
                        image {
                            url
                            altText
                        }
                        blog {
                            id
                            title
                            handle
                        }
                        url: onlineStoreUrl
                    }
                    pages {
                        id
                        title
                        handle
                        url: onlineStoreUrl
                    }
                    queries {
                        text
                        styledText
                    }
                }
            }
            """.formatted(typesParam);

        Map<String, Object> variables = new HashMap<>();
        variables.put("query", query);
        variables.put("limit", limit);

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, graphqlQuery, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("predictiveSearch")) {
                        return objectMapper.convertValue(data.get("predictiveSearch"), PredictiveSearchResult.class);
                    }
                    return null;
                });
    }

    /**
     * Perform a full predictive search (all types).
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param query Search query
     * @param limit Limit per type
     * @return Predictive search result
     */
    public Mono<PredictiveSearchResult> predictiveSearchAll(String shop, String storefrontAccessToken,
                                                             String query, int limit) {
        return predictiveSearch(shop, storefrontAccessToken, query,
                Arrays.asList(SearchType.PRODUCT, SearchType.COLLECTION, SearchType.ARTICLE, SearchType.PAGE, SearchType.QUERY),
                limit);
    }

    /**
     * Search for products only.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param query Search query
     * @param limit Limit
     * @return Search result with products only
     */
    public Mono<PredictiveSearchResult> searchProducts(String shop, String storefrontAccessToken,
                                                        String query, int limit) {
        return predictiveSearch(shop, storefrontAccessToken, query, List.of(SearchType.PRODUCT), limit);
    }
}
