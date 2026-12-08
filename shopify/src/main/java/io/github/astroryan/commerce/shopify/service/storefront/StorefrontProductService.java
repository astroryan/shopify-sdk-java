package io.github.astroryan.commerce.shopify.service.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.storefront.product.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for browsing products via Storefront API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontProductService {

    private final StorefrontGraphQLClient storefrontClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String PRODUCT_FRAGMENT = """
            fragment ProductFields on Product {
                id
                handle
                title
                description
                descriptionHtml
                vendor
                productType
                tags
                availableForSale
                createdAt
                updatedAt
                publishedAt
                onlineStoreUrl
                totalInventory
                requiresSellingPlan
                featuredImage { id url altText width height }
                priceRange {
                    minVariantPrice { amount currencyCode }
                    maxVariantPrice { amount currencyCode }
                }
                compareAtPriceRange {
                    minVariantPrice { amount currencyCode }
                    maxVariantPrice { amount currencyCode }
                }
                seo { title description }
                options { id name values }
            }
            """;

    public Mono<StorefrontProduct> getProductByHandle(String shop, String storefrontAccessToken, String handle) {
        String query = PRODUCT_FRAGMENT + """
            query getProductByHandle($handle: String!) {
                product(handle: $handle) {
                    ...ProductFields
                    variants(first: 100) {
                        edges {
                            node {
                                id title sku barcode
                                availableForSale currentlyNotInStock quantityAvailable
                                price { amount currencyCode }
                                compareAtPrice { amount currencyCode }
                                image { id url altText }
                                selectedOptions { name value }
                            }
                        }
                    }
                    images(first: 20) {
                        edges {
                            node { id url altText width height }
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("handle", handle);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> extractProduct(response.getData(), "product"));
    }

    public Mono<StorefrontProduct> getProductById(String shop, String storefrontAccessToken, String productId) {
        String query = PRODUCT_FRAGMENT + """
            query getProductById($id: ID!) {
                product(id: $id) {
                    ...ProductFields
                    variants(first: 100) {
                        edges {
                            node {
                                id title sku barcode
                                availableForSale currentlyNotInStock quantityAvailable
                                price { amount currencyCode }
                                compareAtPrice { amount currencyCode }
                                image { id url altText }
                                selectedOptions { name value }
                            }
                        }
                    }
                    images(first: 20) {
                        edges {
                            node { id url altText width height }
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", productId);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> extractProduct(response.getData(), "product"));
    }

    public Mono<StorefrontProductConnection> getProducts(String shop, String storefrontAccessToken,
            int first, String after, String query, String sortKey, Boolean reverse) {
        String graphqlQuery = PRODUCT_FRAGMENT + """
            query getProducts($first: Int!, $after: String, $query: String, $sortKey: ProductSortKeys, $reverse: Boolean) {
                products(first: $first, after: $after, query: $query, sortKey: $sortKey, reverse: $reverse) {
                    edges {
                        node { ...ProductFields }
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
                        if (data != null && data.has("products")) {
                            return objectMapper.treeToValue(data.get("products"), StorefrontProductConnection.class);
                        }
                        return new StorefrontProductConnection();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse products response", e);
                    }
                });
    }

    public Mono<List<StorefrontProduct>> getProductRecommendations(String shop, String storefrontAccessToken, String productId) {
        String query = PRODUCT_FRAGMENT + """
            query getProductRecommendations($productId: ID!) {
                productRecommendations(productId: $productId) {
                    ...ProductFields
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("productId", productId);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("productRecommendations") && !data.get("productRecommendations").isNull()) {
                            return objectMapper.convertValue(data.get("productRecommendations"),
                                    objectMapper.getTypeFactory().constructCollectionType(List.class, StorefrontProduct.class));
                        }
                        return List.<StorefrontProduct>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse product recommendations response", e);
                    }
                });
    }

    public Mono<ProductVariant> getVariantById(String shop, String storefrontAccessToken, String variantId) {
        String query = """
            query getVariant($id: ID!) {
                node(id: $id) {
                    ... on ProductVariant {
                        id title sku barcode
                        availableForSale currentlyNotInStock quantityAvailable
                        requiresShipping weight weightUnit
                        price { amount currencyCode }
                        compareAtPrice { amount currencyCode }
                        unitPrice { amount currencyCode }
                        image { id url altText width height }
                        selectedOptions { name value }
                        product { id title handle }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", variantId);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("node") && !data.get("node").isNull()) {
                            return objectMapper.treeToValue(data.get("node"), ProductVariant.class);
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse variant response", e);
                    }
                });
    }

    private StorefrontProduct extractProduct(JsonNode data, String field) {
        try {
            if (data != null && data.has(field) && !data.get(field).isNull()) {
                return objectMapper.treeToValue(data.get(field), StorefrontProduct.class);
            }
            return null;
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse product response", e);
        }
    }
}
