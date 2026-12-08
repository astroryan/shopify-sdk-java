package io.github.astroryan.commerce.shopify.service.tag;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class TagService {

    private final ShopifyGraphQLClient graphQLClient;

    public Mono<JsonNode> addTags(String shop, String accessToken, String resourceId, List<String> tags) {
        String mutation = """
            mutation tagsAdd($id: ID!, $tags: [String!]!) {
                tagsAdd(id: $id, tags: $tags) {
                    node { id }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", resourceId, "tags", tags))
                .map(r -> extractMutationResult(r, "tagsAdd"));
    }

    public Mono<JsonNode> removeTags(String shop, String accessToken, String resourceId, List<String> tags) {
        String mutation = """
            mutation tagsRemove($id: ID!, $tags: [String!]!) {
                tagsRemove(id: $id, tags: $tags) {
                    node { id }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", resourceId, "tags", tags))
                .map(r -> extractMutationResult(r, "tagsRemove"));
    }

    private JsonNode extractMutationResult(io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse response, String mutationName) {
        JsonNode data = response.getData();
        if (data != null && data.has(mutationName)) {
            JsonNode result = data.get(mutationName);
            if (result.has("userErrors") && result.get("userErrors").isArray() && result.get("userErrors").size() > 0)
                throw new ShopifyApiException("Mutation failed: " + result.get("userErrors").toString());
            return result;
        }
        return null;
    }
}
