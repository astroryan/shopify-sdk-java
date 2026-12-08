package io.github.astroryan.commerce.shopify.service.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.storefront.collection.*;
import io.github.astroryan.commerce.shopify.model.storefront.product.StorefrontProductConnection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for browsing collections via Storefront API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontCollectionService {

    private final StorefrontGraphQLClient storefrontClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String COLLECTION_FRAGMENT = """
            fragment CollectionFields on Collection {
                id
                handle
                title
                description
                descriptionHtml
                image { id url altText width height }
                seo { title description }
                updatedAt
                onlineStoreUrl
            }
            """;

    public Mono<StorefrontCollection> getCollectionByHandle(String shop, String storefrontAccessToken, String handle) {
        String query = COLLECTION_FRAGMENT + """
            query getCollectionByHandle($handle: String!) {
                collection(handle: $handle) {
                    ...CollectionFields
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("handle", handle);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> extractCollection(response.getData(), "collection"));
    }

    public Mono<StorefrontCollection> getCollectionById(String shop, String storefrontAccessToken, String collectionId) {
        String query = COLLECTION_FRAGMENT + """
            query getCollectionById($id: ID!) {
                collection(id: $id) {
                    ...CollectionFields
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", collectionId);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> extractCollection(response.getData(), "collection"));
    }

    public Mono<StorefrontCollectionConnection> getCollections(String shop, String storefrontAccessToken,
            int first, String after, String query, String sortKey, Boolean reverse) {
        String graphqlQuery = COLLECTION_FRAGMENT + """
            query getCollections($first: Int!, $after: String, $query: String, $sortKey: CollectionSortKeys, $reverse: Boolean) {
                collections(first: $first, after: $after, query: $query, sortKey: $sortKey, reverse: $reverse) {
                    edges {
                        node { ...CollectionFields }
                        cursor
                    }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        if (query != null) variables.put("query", query);
        if (sortKey != null) variables.put("sortKey", sortKey);
        if (reverse != null) variables.put("reverse", reverse);

        return storefrontClient.query(shop, storefrontAccessToken, graphqlQuery, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("collections")) {
                            return objectMapper.treeToValue(data.get("collections"), StorefrontCollectionConnection.class);
                        }
                        return new StorefrontCollectionConnection();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse collections response", e);
                    }
                });
    }

    public Mono<StorefrontProductConnection> getCollectionProducts(String shop, String storefrontAccessToken,
            String collectionHandle, int first, String after, String sortKey, Boolean reverse, List<String> filters) {
        String query = """
            query getCollectionProducts($handle: String!, $first: Int!, $after: String, $sortKey: ProductCollectionSortKeys, $reverse: Boolean, $filters: [ProductFilter!]) {
                collection(handle: $handle) {
                    products(first: $first, after: $after, sortKey: $sortKey, reverse: $reverse, filters: $filters) {
                        edges {
                            node {
                                id handle title description vendor productType tags
                                availableForSale totalInventory
                                featuredImage { id url altText }
                                priceRange {
                                    minVariantPrice { amount currencyCode }
                                    maxVariantPrice { amount currencyCode }
                                }
                                compareAtPriceRange {
                                    minVariantPrice { amount currencyCode }
                                    maxVariantPrice { amount currencyCode }
                                }
                                variants(first: 5) {
                                    edges {
                                        node {
                                            id title sku availableForSale
                                            price { amount currencyCode }
                                            compareAtPrice { amount currencyCode }
                                        }
                                    }
                                }
                            }
                            cursor
                        }
                        pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                        filters {
                            id label type
                            values { id label count input }
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("handle", collectionHandle);
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        if (sortKey != null) variables.put("sortKey", sortKey);
        if (reverse != null) variables.put("reverse", reverse);
        if (filters != null) variables.put("filters", filters);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("collection") && !data.get("collection").isNull()) {
                            JsonNode collection = data.get("collection");
                            if (collection.has("products")) {
                                return objectMapper.treeToValue(collection.get("products"), StorefrontProductConnection.class);
                            }
                        }
                        return new StorefrontProductConnection();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse collection products response", e);
                    }
                });
    }

    private StorefrontCollection extractCollection(JsonNode data, String field) {
        try {
            if (data != null && data.has(field) && !data.get(field).isNull()) {
                return objectMapper.treeToValue(data.get(field), StorefrontCollection.class);
            }
            return null;
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse collection response", e);
        }
    }
}
