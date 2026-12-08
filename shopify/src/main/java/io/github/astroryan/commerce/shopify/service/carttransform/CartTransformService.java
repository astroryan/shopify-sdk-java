package io.github.astroryan.commerce.shopify.service.carttransform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.carttransform.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class CartTransformService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<CartTransformConnection> getCartTransforms(String shop, String accessToken, int first, String after) {
        String query = """
            query getCartTransforms($first: Int!, $after: String) {
                cartTransforms(first: $first, after: $after) {
                    edges { node { id functionId blockOnFailure } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "cartTransforms", CartTransformConnection.class));
    }

    /**
     * Creates a cart transform for the function with the given handle.
     */
    public Mono<CartTransform> createCartTransformByHandle(String shop, String accessToken, String functionHandle, boolean blockOnFailure) {
        String mutation = """
            mutation cartTransformCreate($functionHandle: String!, $blockOnFailure: Boolean) {
                cartTransformCreate(functionHandle: $functionHandle, blockOnFailure: $blockOnFailure) {
                    cartTransform { id functionId blockOnFailure }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("functionHandle", functionHandle, "blockOnFailure", blockOnFailure))
                .map(r -> extractFromMutationResponse(r, "cartTransformCreate", "cartTransform", CartTransform.class));
    }

    /**
     * @deprecated {@code cartTransformCreate} no longer takes a function ID; it takes the function handle.
     *             Use {@link #createCartTransformByHandle(String, String, String, boolean)}.
     *             This method first reads the handle of the function, then creates the cart transform.
     */
    @Deprecated
    public Mono<CartTransform> createCartTransform(String shop, String accessToken, String functionId, boolean blockOnFailure) {
        String query = "query getFunctionHandle($id: String!) { shopifyFunction(id: $id) { handle } }";
        return graphQLClient.query(shop, accessToken, query, Map.of("id", functionId))
                .flatMap(r -> {
                    JsonNode data = r.getData();
                    if (data == null || !data.path("shopifyFunction").hasNonNull("handle"))
                        return Mono.error(new ShopifyApiException("Function not found: " + functionId));
                    return createCartTransformByHandle(shop, accessToken, data.get("shopifyFunction").get("handle").asText(), blockOnFailure);
                });
    }

    public Mono<String> deleteCartTransform(String shop, String accessToken, String id) {
        String mutation = """
            mutation cartTransformDelete($id: ID!) {
                cartTransformDelete(id: $id) {
                    deletedId
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id))
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("cartTransformDelete") && data.get("cartTransformDelete").has("deletedId"))
                        return data.get("cartTransformDelete").get("deletedId").asText();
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
