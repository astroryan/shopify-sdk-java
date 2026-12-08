package io.github.astroryan.commerce.shopify.service.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.catalog.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class CatalogService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Catalog> getCatalog(String shop, String accessToken, String id) {
        String query = """
            query getCatalog($id: ID!) {
                catalog(id: $id) { id title status priceList { id name currency } publication { id } createdAt }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .map(r -> extractFromResponse(r, "catalog", Catalog.class));
    }

    public Mono<CatalogConnection> getCatalogs(String shop, String accessToken, int first, String after) {
        String query = """
            query getCatalogs($first: Int!, $after: String) {
                catalogs(first: $first, after: $after) {
                    edges { node { id title status createdAt } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "catalogs", CatalogConnection.class));
    }

    public Mono<Integer> getCatalogsCount(String shop, String accessToken) {
        String query = "query { catalogsCount { count } }";
        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("catalogsCount")) return data.get("catalogsCount").get("count").asInt();
                    return 0;
                });
    }

    public Mono<Catalog> createCatalog(String shop, String accessToken, String title, Map<String, Object> context) {
        String mutation = """
            mutation catalogCreate($input: CatalogCreateInput!) {
                catalogCreate(input: $input) {
                    catalog { id title status createdAt }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> input = new HashMap<>();
        input.put("title", title);
        if (context != null) input.put("context", context);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", input))
                .map(r -> extractFromMutationResponse(r, "catalogCreate", "catalog", Catalog.class));
    }

    public Mono<Catalog> updateCatalog(String shop, String accessToken, String id, String title) {
        String mutation = """
            mutation catalogUpdate($id: ID!, $input: CatalogUpdateInput!) {
                catalogUpdate(id: $id, input: $input) {
                    catalog { id title status }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> input = new HashMap<>();
        if (title != null) input.put("title", title);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id, "input", input))
                .map(r -> extractFromMutationResponse(r, "catalogUpdate", "catalog", Catalog.class));
    }

    public Mono<String> deleteCatalog(String shop, String accessToken, String id) {
        String mutation = """
            mutation catalogDelete($id: ID!) {
                catalogDelete(id: $id) {
                    deletedId
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id))
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("catalogDelete") && data.get("catalogDelete").has("deletedId"))
                        return data.get("catalogDelete").get("deletedId").asText();
                    return null;
                });
    }

    private <T> T extractFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) return objectMapper.treeToValue(data.get(field), clazz);
            return null;
        } catch (Exception e) { throw new ShopifyApiException("Failed to parse " + field + " response", e); }
    }

    private <T> T extractFromMutationResponse(GraphQLResponse response, String mutation, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutation)) {
                JsonNode node = data.get(mutation);
                if (node.has("userErrors") && node.get("userErrors").isArray() && node.get("userErrors").size() > 0)
                    throw new ShopifyApiException("Mutation failed: " + node.get("userErrors").toString());
                if (node.has(field) && !node.get(field).isNull()) return objectMapper.treeToValue(node.get(field), clazz);
            }
            return null;
        } catch (ShopifyApiException e) { throw e; }
        catch (Exception e) { throw new ShopifyApiException("Failed to parse " + mutation + " response", e); }
    }
}
