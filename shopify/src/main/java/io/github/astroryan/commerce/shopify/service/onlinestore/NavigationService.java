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
 * Service for managing Shopify navigation menus.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NavigationService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves a single menu by ID.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param menuId      the menu ID
     * @return Mono of Menu
     */
    public Mono<Menu> getMenu(String shop, String accessToken, String menuId) {
        String query = """
            query getMenu($id: ID!) {
                menu(id: $id) {
                    id
                    title
                    handle
                    items {
                        id
                        title
                        url
                        type
                        resourceId
                        tags
                        items {
                            id
                            title
                            url
                            type
                            resourceId
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", menuId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractMenuFromResponse);
    }

    /**
     * Retrieves a menu by handle.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param handle      the menu handle
     * @return Mono of Menu
     */
    public Mono<Menu> getMenuByHandle(String shop, String accessToken, String handle) {
        String query = """
            query getMenuByHandle($query: String!) {
                menus(first: 250, query: $query) {
                    nodes {
                        id
                        title
                        handle
                        items {
                            id
                            title
                            url
                            type
                            resourceId
                            tags
                            items {
                                id
                                title
                                url
                                type
                                resourceId
                            }
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("query", "handle:" + handle);

        // The menu query no longer takes a handle: search the menus and pick the exact match
        return graphQLClient.query(shop, accessToken, query, variables)
                .flatMap(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null) {
                            for (JsonNode menuNode : data.path("menus").path("nodes")) {
                                if (handle.equals(menuNode.path("handle").asText())) {
                                    return Mono.just(objectMapper.treeToValue(menuNode, Menu.class));
                                }
                            }
                        }
                        return Mono.empty();
                    } catch (Exception e) {
                        log.error("Error extracting menu from response", e);
                        return Mono.error(new ShopifyApiException("Failed to parse menu response", e));
                    }
                });
    }

    /**
     * Retrieves a list of menus with pagination.
     *
     * @param shop        the shop domain
     * @param accessToken the access token
     * @param first       the number of menus to retrieve
     * @param after       the cursor for pagination
     * @return Mono of MenuConnection
     */
    public Mono<MenuConnection> getMenus(String shop, String accessToken, Integer first, String after) {
        String graphQLQuery = """
            query getMenus($first: Int!, $after: String) {
                menus(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            title
                            handle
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
                .map(this::extractMenuConnectionFromResponse);
    }

    private Menu extractMenuFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("menu")) {
                JsonNode menuNode = data.get("menu");
                if (!menuNode.isNull()) {
                    return objectMapper.treeToValue(menuNode, Menu.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting menu from response", e);
            throw new ShopifyApiException("Failed to parse menu response", e);
        }
    }

    private MenuConnection extractMenuConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("menus")) {
                JsonNode menusNode = data.get("menus");
                return objectMapper.treeToValue(menusNode, MenuConnection.class);
            }
            return new MenuConnection();
        } catch (Exception e) {
            log.error("Error extracting menu connection from response", e);
            throw new ShopifyApiException("Failed to parse menus response", e);
        }
    }
}
