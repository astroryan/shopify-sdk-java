package io.github.astroryan.commerce.shopify.service.collection;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.collection.*;
import io.github.astroryan.commerce.shopify.model.common.ApiVersion;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify collections.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CollectionService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Collection> getCollection(String shop, String accessToken, String collectionId) {
        String query = """
            query getCollection($id: ID!) {
                collection(id: $id) {
                    id
                    title
                    handle
                    descriptionHtml
                    sortOrder
                    templateSuffix
                    productsCount { count precision }
                    image { id url altText width height }
                    seo { title description }
                    ruleSet { appliedDisjunctively rules { column relation condition } }
                    updatedAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", collectionId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractCollectionFromResponse);
    }

    public Mono<CollectionConnection> getCollections(String shop, String accessToken, int first, String after, String query) {
        String gqlQuery = """
            query getCollections($first: Int!, $after: String, $query: String) {
                collections(first: $first, after: $after, query: $query) {
                    edges {
                        node {
                            id
                            title
                            handle
                            descriptionHtml
                            sortOrder
                            productsCount { count precision }
                            updatedAt
                        }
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

        return graphQLClient.query(shop, accessToken, gqlQuery, variables)
                .map(this::extractCollectionConnectionFromResponse);
    }

    // Before API version 2026-07, collectionCreate and collectionUpdate take `input: CollectionInput!`
    private boolean usesCollectionInput() {
        ApiVersion apiVersion = graphQLClient.getApiVersion();
        return apiVersion != null && apiVersion.getVersion().compareTo("2026-07") < 0;
    }

    // Valid up to API version 2026-04 only
    private static final String COLLECTION_CREATE_WITH_INPUT = """
            mutation collectionCreate($input: CollectionInput!) {
                collectionCreate(input: $input) {
                    collection { id title handle descriptionHtml sortOrder updatedAt }
                    userErrors { field message }
                }
            }
            """;

    // Valid up to API version 2026-04 only
    private static final String COLLECTION_UPDATE_WITH_INPUT = """
            mutation collectionUpdate($input: CollectionInput!) {
                collectionUpdate(input: $input) {
                    collection { id title handle descriptionHtml sortOrder updatedAt }
                    userErrors { field message }
                }
            }
            """;

    private Mono<Collection> saveWithCollectionInput(String shop, String accessToken, String mutation, String mutationName, Map<String, Object> input) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCollectionFromMutationResponse(response, mutationName));
    }

    /**
     * Creates a collection. From API version 2026-07, products of the input are added after the
     * collection is created, and an input with a rule set is rejected: collectionCreate then takes
     * collection sources, which this SDK does not model.
     */
    public Mono<Collection> createCollection(String shop, String accessToken, CollectionInput input) {
        if (usesCollectionInput()) {
            return saveWithCollectionInput(shop, accessToken, COLLECTION_CREATE_WITH_INPUT, "collectionCreate",
                    objectMapper.convertValue(input, Map.class));
        }

        String mutation = """
            mutation collectionCreate($collection: CollectionCreateInput!) {
                collectionCreate(collection: $collection) {
                    collection {
                        id
                        title
                        handle
                        descriptionHtml
                        sortOrder
                        updatedAt
                    }
                    userErrors { field message }
                }
            }
            """;

        if (input.getRuleSet() != null) {
            return Mono.error(new IllegalArgumentException(
                    "collectionCreate no longer accepts a rule set; rule-based collections need collection sources"));
        }
        Map<String, Object> collection = toCollectionInputMap(input);
        List<String> productIds = input.getProducts();

        Map<String, Object> variables = new HashMap<>();
        variables.put("collection", collection);

        Mono<Collection> created = graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCollectionFromMutationResponse(response, "collectionCreate"));
        if (productIds == null || productIds.isEmpty()) {
            return created;
        }
        return created.flatMap(result ->
                addProductsToCollection(shop, accessToken, result.getId().getValue(), productIds).thenReturn(result));
    }

    // CollectionCreateInput and CollectionUpdateInput have neither ruleSet nor products
    private Map<String, Object> toCollectionInputMap(CollectionInput input) {
        Map<String, Object> collection = new HashMap<>(objectMapper.convertValue(input, Map.class));
        collection.remove("ruleSet");
        collection.remove("products");
        return collection;
    }

    /**
     * Updates a collection. From API version 2026-07, an input with a rule set or products is
     * rejected: collectionUpdate then takes collection sources, which this SDK does not model.
     * Use {@link #addProductsToCollection} and {@link #removeProductsFromCollection} for products.
     */
    public Mono<Collection> updateCollection(String shop, String accessToken, String collectionId, CollectionInput input) {
        if (usesCollectionInput()) {
            Map<String, Object> inputWithId = new HashMap<>(objectMapper.convertValue(input, Map.class));
            inputWithId.put("id", collectionId);
            return saveWithCollectionInput(shop, accessToken, COLLECTION_UPDATE_WITH_INPUT, "collectionUpdate", inputWithId);
        }

        String mutation = """
            mutation collectionUpdate($collection: CollectionUpdateInput!) {
                collectionUpdate(collection: $collection) {
                    collection {
                        id
                        title
                        handle
                        descriptionHtml
                        sortOrder
                        updatedAt
                    }
                    userErrors { field message }
                }
            }
            """;

        if (input.getRuleSet() != null || input.getProducts() != null) {
            return Mono.error(new IllegalArgumentException(
                    "collectionUpdate no longer accepts a rule set or products; use collection sources or addProductsToCollection"));
        }
        Map<String, Object> inputWithId = toCollectionInputMap(input);
        inputWithId.put("id", collectionId);

        Map<String, Object> variables = new HashMap<>();
        variables.put("collection", inputWithId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCollectionFromMutationResponse(response, "collectionUpdate"));
    }

    public Mono<String> deleteCollection(String shop, String accessToken, String collectionId) {
        String mutation = """
            mutation collectionDelete($input: CollectionDeleteInput!) {
                collectionDelete(input: $input) {
                    deletedCollectionId
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", Map.of("id", collectionId));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("collectionDelete")) {
                        JsonNode result = data.get("collectionDelete");
                        checkUserErrors(result);
                        if (result.has("deletedCollectionId")) {
                            return result.get("deletedCollectionId").asText();
                        }
                    }
                    return null;
                });
    }

    public Mono<Collection> addProductsToCollection(String shop, String accessToken, String collectionId, List<String> productIds) {
        String mutation = """
            mutation collectionAddProducts($id: ID!, $productIds: [ID!]!) {
                collectionAddProducts(id: $id, productIds: $productIds) {
                    collection {
                        id
                        title
                        productsCount { count precision }
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", collectionId);
        variables.put("productIds", productIds);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractCollectionFromMutationResponse(response, "collectionAddProducts"));
    }

    public Mono<Collection> removeProductsFromCollection(String shop, String accessToken, String collectionId, List<String> productIds) {
        String mutation = """
            mutation collectionRemoveProducts($id: ID!, $productIds: [ID!]!) {
                collectionRemoveProducts(id: $id, productIds: $productIds) {
                    job { id }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", collectionId);
        variables.put("productIds", productIds);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .doOnNext(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("collectionRemoveProducts")) {
                        checkUserErrors(data.get("collectionRemoveProducts"));
                    }
                })
                .flatMap(response -> getCollection(shop, accessToken, collectionId));
    }

    public Mono<Collection> publishCollection(String shop, String accessToken, String collectionId, List<String> publicationIds) {
        String mutation = """
            mutation publishablePublish($id: ID!, $input: [PublicationInput!]!) {
                publishablePublish(id: $id, input: $input) {
                    publishable { ... on Collection { id title } }
                    userErrors { field message }
                }
            }
            """;

        List<Map<String, String>> publications = publicationIds.stream()
                .map(pubId -> Map.of("publicationId", pubId))
                .toList();

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", collectionId);
        variables.put("input", publications);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("publishablePublish")) {
                            checkUserErrors(data.get("publishablePublish"));
                            JsonNode publishable = data.get("publishablePublish").get("publishable");
                            if (publishable != null && !publishable.isNull()) {
                                return objectMapper.treeToValue(publishable, Collection.class);
                            }
                        }
                        return null;
                    } catch (ShopifyApiException e) {
                        throw e;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse publish response", e);
                    }
                });
    }

    private Collection extractCollectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("collection") && !data.get("collection").isNull()) {
                return objectMapper.treeToValue(data.get("collection"), Collection.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting collection from response", e);
            throw new ShopifyApiException("Failed to parse collection response", e);
        }
    }

    private CollectionConnection extractCollectionConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("collections") && !data.get("collections").isNull()) {
                return objectMapper.treeToValue(data.get("collections"), CollectionConnection.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting collections from response", e);
            throw new ShopifyApiException("Failed to parse collections response", e);
        }
    }

    private Collection extractCollectionFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode result = data.get(mutationName);
                checkUserErrors(result);
                if (result.has("collection") && !result.get("collection").isNull()) {
                    return objectMapper.treeToValue(result.get("collection"), Collection.class);
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting collection from mutation response", e);
            throw new ShopifyApiException("Failed to parse collection mutation response", e);
        }
    }

    private void checkUserErrors(JsonNode result) {
        JsonNode userErrors = result.path("userErrors");
        if (userErrors.isArray() && userErrors.size() > 0) {
            throw new ShopifyApiException("Collection mutation failed: " + userErrors);
        }
    }
}
