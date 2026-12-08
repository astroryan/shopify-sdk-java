package io.github.astroryan.commerce.shopify.service.savedsearch;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.savedsearch.SavedSearch;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class SavedSearchService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<SavedSearch> createSavedSearch(String shop, String accessToken, String name, String query, String resourceType) {
        String mutation = """
            mutation savedSearchCreate($input: SavedSearchCreateInput!) {
                savedSearchCreate(input: $input) {
                    savedSearch { id name query resourceType filters { key value } }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> input = new HashMap<>();
        input.put("name", name);
        input.put("query", query);
        input.put("resourceType", resourceType);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", input))
                .map(r -> extractFromMutationResponse(r, "savedSearchCreate", "savedSearch", SavedSearch.class));
    }

    public Mono<SavedSearch> updateSavedSearch(String shop, String accessToken, String id, String name, String query) {
        String mutation = """
            mutation savedSearchUpdate($input: SavedSearchUpdateInput!) {
                savedSearchUpdate(input: $input) {
                    savedSearch { id name query resourceType filters { key value } }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> input = new HashMap<>();
        input.put("id", id);
        if (name != null) input.put("name", name);
        if (query != null) input.put("query", query);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", input))
                .map(r -> extractFromMutationResponse(r, "savedSearchUpdate", "savedSearch", SavedSearch.class));
    }

    public Mono<String> deleteSavedSearch(String shop, String accessToken, String id) {
        String mutation = """
            mutation savedSearchDelete($input: SavedSearchDeleteInput!) {
                savedSearchDelete(input: $input) {
                    deletedSavedSearchId
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", Map.of("id", id)))
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("savedSearchDelete") && data.get("savedSearchDelete").has("deletedSavedSearchId"))
                        return data.get("savedSearchDelete").get("deletedSavedSearchId").asText();
                    return null;
                });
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
