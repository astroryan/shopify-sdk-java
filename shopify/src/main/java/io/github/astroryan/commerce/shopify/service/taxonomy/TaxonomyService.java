package io.github.astroryan.commerce.shopify.service.taxonomy;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.taxonomy.TaxonomyCategory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class TaxonomyService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<JsonNode> getTaxonomy(String shop, String accessToken) {
        String query = """
            query {
                taxonomy {
                    categories(first: 250) {
                        edges { node { id fullName name level isRoot isLeaf parentId } cursor }
                        pageInfo { hasNextPage endCursor }
                    }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("taxonomy")) return data.get("taxonomy");
                    return null;
                });
    }

    public Mono<TaxonomyCategory> getTaxonomyCategory(String shop, String accessToken, String id) {
        String query = """
            query getTaxonomyCategory($id: ID!) {
                node(id: $id) {
                    ... on TaxonomyCategory { id fullName name level isRoot isLeaf parentId }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .flatMap(r -> {
                    try {
                        JsonNode data = r.getData();
                        if (data != null && data.path("node").hasNonNull("id")) {
                            return Mono.just(objectMapper.treeToValue(data.get("node"), TaxonomyCategory.class));
                        }
                        return Mono.empty();
                    } catch (Exception e) { return Mono.error(new ShopifyApiException("Failed to parse taxonomy category response", e)); }
                });
    }
}
