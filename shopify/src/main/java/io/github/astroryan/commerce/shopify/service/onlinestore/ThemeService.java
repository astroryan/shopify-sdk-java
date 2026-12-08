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
 * Service for managing Shopify themes.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ThemeService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves a single theme by ID.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param themeId     the theme ID
     * @return Mono of Theme
     */
    public Mono<Theme> getTheme(String shop, String accessToken, String themeId) {
        String query = """
            query getTheme($id: ID!) {
                theme(id: $id) {
                    id
                    name
                    role
                    processing
                    themeStoreId
                    createdAt
                    updatedAt
                    prefix
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", themeId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractThemeFromResponse);
    }

    /**
     * Retrieves a list of themes with pagination.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param first       the number of themes to retrieve
     * @param after       the cursor for pagination
     * @return Mono of ThemeConnection
     */
    public Mono<ThemeConnection> getThemes(String shop, String accessToken, Integer first, String after) {
        String graphQLQuery = """
            query getThemes($first: Int!, $after: String) {
                themes(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            name
                            role
                            processing
                            themeStoreId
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

        return graphQLClient.query(shop, accessToken, graphQLQuery, variables)
                .map(this::extractThemeConnectionFromResponse);
    }

    /**
     * Publishes a theme.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param themeId     the theme ID
     * @return Mono of Theme
     */
    public Mono<Theme> publishTheme(String shop, String accessToken, String themeId) {
        String mutation = """
            mutation themePublish($id: ID!) {
                themePublish(id: $id) {
                    theme {
                        id
                        name
                        role
                        processing
                        themeStoreId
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
        variables.put("id", themeId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractThemeFromMutationResponse(response, "themePublish"));
    }

    /**
     * Updates a theme.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param themeId     the theme ID
     * @param name        the new name for the theme
     * @return Mono of Theme
     */
    public Mono<Theme> updateTheme(String shop, String accessToken, String themeId, String name) {
        String mutation = """
            mutation themeUpdate($id: ID!, $input: OnlineStoreThemeInput!) {
                themeUpdate(id: $id, input: $input) {
                    theme {
                        id
                        name
                        role
                        processing
                        themeStoreId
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

        Map<String, Object> input = new HashMap<>();
        input.put("name", name);

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", themeId);
        variables.put("input", input);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractThemeFromMutationResponse(response, "themeUpdate"));
    }

    /**
     * Deletes a theme.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param themeId     the theme ID
     * @return Mono of String (deleted theme ID)
     */
    public Mono<String> deleteTheme(String shop, String accessToken, String themeId) {
        String mutation = """
            mutation themeDelete($id: ID!) {
                themeDelete(id: $id) {
                    deletedThemeId
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", themeId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(this::extractDeletedThemeIdFromResponse);
    }

    private Theme extractThemeFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("theme")) {
                JsonNode themeNode = data.get("theme");
                if (!themeNode.isNull()) {
                    return objectMapper.treeToValue(themeNode, Theme.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting theme from response", e);
            throw new ShopifyApiException("Failed to parse theme response", e);
        }
    }

    private ThemeConnection extractThemeConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("themes")) {
                JsonNode themesNode = data.get("themes");
                return objectMapper.treeToValue(themesNode, ThemeConnection.class);
            }
            return new ThemeConnection();
        } catch (Exception e) {
            log.error("Error extracting theme connection from response", e);
            throw new ShopifyApiException("Failed to parse themes response", e);
        }
    }

    private Theme extractThemeFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode mutationNode = data.get(mutationName);
                checkUserErrors(mutationNode, "Theme mutation failed");
                if (mutationNode.has("theme")) {
                    JsonNode themeNode = mutationNode.get("theme");
                    if (!themeNode.isNull()) {
                        return objectMapper.treeToValue(themeNode, Theme.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting theme from mutation response", e);
            throw new ShopifyApiException("Failed to parse theme mutation response", e);
        }
    }

    private String extractDeletedThemeIdFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("themeDelete")) {
                JsonNode mutationNode = data.get("themeDelete");
                checkUserErrors(mutationNode, "Theme deletion failed");
                if (mutationNode.has("deletedThemeId")) {
                    return mutationNode.get("deletedThemeId").asText();
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting deleted theme ID from response", e);
            throw new ShopifyApiException("Failed to parse theme delete response", e);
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
