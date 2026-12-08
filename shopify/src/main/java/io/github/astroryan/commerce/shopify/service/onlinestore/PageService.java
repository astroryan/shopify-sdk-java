package io.github.astroryan.commerce.shopify.service.onlinestore;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.onlinestore.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify pages.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PageService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves a single page by ID.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param pageId      the page ID
     * @return Mono of Page
     */
    public Mono<Page> getPage(String shop, String accessToken, String pageId) {
        String query = """
            query getPage($id: ID!) {
                page(id: $id) {
                    id
                    title
                    body
                    handle
                    isPublished
                    publishedAt
                    templateSuffix
                    createdAt
                    updatedAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", pageId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractPageFromResponse);
    }

    /**
     * Retrieves a list of pages with pagination.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param first       the number of pages to retrieve
     * @param after       the cursor for pagination
     * @param query       the search query (optional)
     * @return Mono of PageConnection
     */
    public Mono<PageConnection> getPages(String shop, String accessToken, Integer first, String after, String query) {
        String graphQLQuery = """
            query getPages($first: Int!, $after: String, $query: String) {
                pages(first: $first, after: $after, query: $query) {
                    edges {
                        node {
                            id
                            title
                            handle
                            isPublished
                            publishedAt
                            createdAt
                            updatedAt
                        }
                        cursor
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first != null ? first : 10);
        if (after != null) {
            variables.put("after", after);
        }
        if (query != null) {
            variables.put("query", query);
        }

        return graphQLClient.query(shop, accessToken, graphQLQuery, variables)
                .map(this::extractPageConnectionFromResponse);
    }

    /**
     * Creates a new page.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param input       the page input
     * @return Mono of Page
     */
    public Mono<Page> createPage(String shop, String accessToken, PageInput input) {
        String mutation = """
            mutation pageCreate($page: PageCreateInput!) {
                pageCreate(page: $page) {
                    page {
                        id
                        title
                        body
                        handle
                        isPublished
                        publishedAt
                        templateSuffix
                        createdAt
                        updatedAt
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("page", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractPageFromMutationResponse(response, "pageCreate"));
    }

    /**
     * Updates an existing page.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param pageId      the page ID
     * @param input       the page input
     * @return Mono of Page
     */
    public Mono<Page> updatePage(String shop, String accessToken, String pageId, PageInput input) {
        String mutation = """
            mutation pageUpdate($id: ID!, $page: PageUpdateInput!) {
                pageUpdate(id: $id, page: $page) {
                    page {
                        id
                        title
                        body
                        handle
                        isPublished
                        publishedAt
                        templateSuffix
                        createdAt
                        updatedAt
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", pageId);
        variables.put("page", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractPageFromMutationResponse(response, "pageUpdate"));
    }

    /**
     * Deletes a page.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param pageId      the page ID
     * @return Mono of String (deleted page ID)
     */
    public Mono<String> deletePage(String shop, String accessToken, String pageId) {
        String mutation = """
            mutation pageDelete($id: ID!) {
                pageDelete(id: $id) {
                    deletedPageId
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", pageId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractDeletedPageIdFromResponse);
    }

    private Page extractPageFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("page")) {
                JsonNode pageNode = data.get("page");
                if (!pageNode.isNull()) {
                    return objectMapper.treeToValue(pageNode, Page.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting page from response", e);
            throw new ShopifyApiException("Failed to parse page response", e);
        }
    }

    private PageConnection extractPageConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("pages")) {
                JsonNode pagesNode = data.get("pages");
                return objectMapper.treeToValue(pagesNode, PageConnection.class);
            }
            return new PageConnection();
        } catch (Exception e) {
            log.error("Error extracting page connection from response", e);
            throw new ShopifyApiException("Failed to parse pages response", e);
        }
    }

    private Page extractPageFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode mutationNode = data.get(mutationName);
                checkUserErrors(mutationNode, "Page mutation failed");
                if (mutationNode.has("page")) {
                    JsonNode pageNode = mutationNode.get("page");
                    if (!pageNode.isNull()) {
                        return objectMapper.treeToValue(pageNode, Page.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting page from mutation response", e);
            throw new ShopifyApiException("Failed to parse page mutation response", e);
        }
    }

    private String extractDeletedPageIdFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("pageDelete")) {
                JsonNode mutationNode = data.get("pageDelete");
                checkUserErrors(mutationNode, "Page deletion failed");
                if (mutationNode.has("deletedPageId")) {
                    return mutationNode.get("deletedPageId").asText();
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting deleted page ID from response", e);
            throw new ShopifyApiException("Failed to parse page delete response", e);
        }
    }

    private void checkUserErrors(JsonNode mutationNode, String errorPrefix) {
        if (mutationNode.has("userErrors")) {
            JsonNode userErrors = mutationNode.get("userErrors");
            if (userErrors.isArray() && userErrors.size() > 0) {
                StringBuilder errorMessage = new StringBuilder(errorPrefix + ": ");
                for (JsonNode error : userErrors) {
                    String field = error.has("field") ? error.get("field").asText() : "unknown";
                    String message = error.has("message") ? error.get("message").asText() : "unknown error";
                    errorMessage.append(String.format("[%s: %s] ", field, message));
                }
                throw new ShopifyApiException(errorMessage.toString());
            }
        }
    }
}
