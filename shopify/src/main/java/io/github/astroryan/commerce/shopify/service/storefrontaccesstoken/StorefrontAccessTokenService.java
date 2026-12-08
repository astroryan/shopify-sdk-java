package io.github.astroryan.commerce.shopify.service.storefrontaccesstoken;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.storefrontaccesstoken.StorefrontAccessToken;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontAccessTokenService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<StorefrontAccessToken> createStorefrontAccessToken(String shop, String accessToken, String title) {
        String mutation = """
            mutation storefrontAccessTokenCreate($input: StorefrontAccessTokenInput!) {
                storefrontAccessTokenCreate(input: $input) {
                    storefrontAccessToken { id title accessToken createdAt }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", Map.of("title", title)))
                .map(r -> extractFromMutationResponse(r, "storefrontAccessTokenCreate", "storefrontAccessToken", StorefrontAccessToken.class));
    }

    public Mono<String> deleteStorefrontAccessToken(String shop, String accessToken, String id) {
        String mutation = """
            mutation storefrontAccessTokenDelete($input: StorefrontAccessTokenDeleteInput!) {
                storefrontAccessTokenDelete(input: $input) {
                    deletedStorefrontAccessTokenId
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", Map.of("id", id)))
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("storefrontAccessTokenDelete") && data.get("storefrontAccessTokenDelete").has("deletedStorefrontAccessTokenId"))
                        return data.get("storefrontAccessTokenDelete").get("deletedStorefrontAccessTokenId").asText();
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
