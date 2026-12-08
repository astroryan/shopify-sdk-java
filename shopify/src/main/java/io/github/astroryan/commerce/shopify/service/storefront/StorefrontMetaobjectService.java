package io.github.astroryan.commerce.shopify.service.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.model.storefront.metaobject.Metaobject;
import io.github.astroryan.commerce.shopify.model.storefront.metaobject.MetaobjectConnection;
import io.github.astroryan.commerce.shopify.model.storefront.metaobject.MetaobjectEdge;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Storefront Metaobject Service for custom content type operations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontMetaobjectService {

    private final StorefrontGraphQLClient storefrontGraphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String METAOBJECT_FIELDS = """
            id
            handle
            type
            updatedAt
            onlineStoreUrl
            fields {
                key
                value
                type
            }
            seo {
                title { value }
                description { value }
            }
            """;

    // MetaobjectSEO returns title and description as metaobject fields; the DTO holds their values
    private JsonNode flattenSeo(JsonNode metaobject) {
        if (metaobject == null || !metaobject.hasNonNull("seo")) {
            return metaobject;
        }
        ObjectNode copy = metaobject.deepCopy();
        ObjectNode seo = (ObjectNode) copy.get("seo");
        seo.set("title", seo.path("title").get("value"));
        seo.set("description", seo.path("description").get("value"));
        return copy;
    }

    /**
     * Get a metaobject by handle.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param handle Metaobject handle (format: type/handle)
     * @return Metaobject
     */
    public Mono<Metaobject> getMetaobjectByHandle(String shop, String storefrontAccessToken, String handle) {
        String query = """
            query getMetaobject($handle: MetaobjectHandleInput!) {
                metaobject(handle: $handle) {
                    %s
                }
            }
            """.formatted(METAOBJECT_FIELDS);

        String[] parts = handle.split("/");
        Map<String, Object> handleInput = new HashMap<>();
        handleInput.put("type", parts[0]);
        handleInput.put("handle", parts.length > 1 ? parts[1] : parts[0]);

        Map<String, Object> variables = new HashMap<>();
        variables.put("handle", handleInput);

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("metaobject")) {
                        return objectMapper.convertValue(flattenSeo(data.get("metaobject")), Metaobject.class);
                    }
                    return null;
                });
    }

    /**
     * List metaobjects by type.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param type Metaobject type
     * @param first Number of metaobjects to fetch
     * @param after Cursor for pagination
     * @return Metaobject connection
     */
    public Mono<MetaobjectConnection> listMetaobjects(String shop, String storefrontAccessToken,
                                                       String type, int first, String after) {
        String query = """
            query listMetaobjects($type: String!, $first: Int!, $after: String) {
                metaobjects(type: $type, first: $first, after: $after) {
                    edges {
                        cursor
                        node {
                            %s
                        }
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
            """.formatted(METAOBJECT_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("type", type);
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("metaobjects")) {
                        Map<String, Object> connection = objectMapper.convertValue(data.get("metaobjects"), Map.class);
                        return mapToMetaobjectConnection(connection);
                    }
                    return null;
                });
    }

    /**
     * List metaobjects with sorting.
     *
     * @param shop Shop domain
     * @param storefrontAccessToken Storefront access token
     * @param type Metaobject type
     * @param first Number of metaobjects to fetch
     * @param sortKey Sort key (e.g., "id", "updated_at", "display_name")
     * @param reverse Whether to reverse the order
     * @return Metaobject connection
     */
    public Mono<MetaobjectConnection> listMetaobjectsSorted(String shop, String storefrontAccessToken,
                                                             String type, int first, String sortKey, boolean reverse) {
        String query = """
            query listMetaobjectsSorted($type: String!, $first: Int!, $sortKey: String, $reverse: Boolean) {
                metaobjects(type: $type, first: $first, sortKey: $sortKey, reverse: $reverse) {
                    edges {
                        cursor
                        node {
                            %s
                        }
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
            """.formatted(METAOBJECT_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("type", type);
        variables.put("first", first);
        variables.put("sortKey", sortKey);
        variables.put("reverse", reverse);

        return storefrontGraphQLClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("metaobjects")) {
                        Map<String, Object> connection = objectMapper.convertValue(data.get("metaobjects"), Map.class);
                        return mapToMetaobjectConnection(connection);
                    }
                    return null;
                });
    }

    private MetaobjectConnection mapToMetaobjectConnection(Map<String, Object> connection) {
        List<Map<String, Object>> edgeList = objectMapper.convertValue(
            connection.get("edges"),
            objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));

        List<MetaobjectEdge> edges = edgeList.stream()
                .map(edge -> {
                    MetaobjectEdge metaobjectEdge = new MetaobjectEdge();
                    metaobjectEdge.setCursor((String) edge.get("cursor"));
                    metaobjectEdge.setNode(objectMapper.convertValue(
                        flattenSeo(objectMapper.valueToTree(edge.get("node"))), Metaobject.class));
                    return metaobjectEdge;
                })
                .toList();

        PageInfo pageInfo = objectMapper.convertValue(connection.get("pageInfo"), PageInfo.class);

        MetaobjectConnection result = new MetaobjectConnection();
        result.setEdges(edges);
        result.setPageInfo(pageInfo);
        return result;
    }
}
