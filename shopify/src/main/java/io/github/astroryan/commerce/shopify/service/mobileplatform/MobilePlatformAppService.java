package io.github.astroryan.commerce.shopify.service.mobileplatform;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.mobileplatform.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class MobilePlatformAppService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<MobilePlatformApplication> getMobilePlatformApplication(String shop, String accessToken, String id) {
        String query = """
            query getMobilePlatformApplication($id: ID!) {
                mobilePlatformApplication(id: $id) {
                    ... on AppleApplication { id universalLinksAppId: appId }
                    ... on AndroidApplication { id androidPackageName: applicationId androidSha256CertFingerprints: sha256CertFingerprints }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .map(r -> extractFromResponse(r, "mobilePlatformApplication", MobilePlatformApplication.class));
    }

    public Mono<MobilePlatformApplicationConnection> getMobilePlatformApplications(String shop, String accessToken, int first, String after) {
        String query = """
            query getMobilePlatformApplications($first: Int!, $after: String) {
                mobilePlatformApplications(first: $first, after: $after) {
                    edges { node { ... on AppleApplication { id universalLinksAppId: appId } ... on AndroidApplication { id androidPackageName: applicationId } } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "mobilePlatformApplications", MobilePlatformApplicationConnection.class));
    }

    public Mono<MobilePlatformApplication> createMobilePlatformApplication(String shop, String accessToken, Map<String, Object> input) {
        String mutation = """
            mutation mobilePlatformApplicationCreate($input: MobilePlatformApplicationCreateInput!) {
                mobilePlatformApplicationCreate(input: $input) {
                    mobilePlatformApplication { ... on AppleApplication { id } ... on AndroidApplication { id } }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", input))
                .map(r -> extractFromMutationResponse(r, "mobilePlatformApplicationCreate", "mobilePlatformApplication", MobilePlatformApplication.class));
    }

    public Mono<MobilePlatformApplication> updateMobilePlatformApplication(String shop, String accessToken, String id, Map<String, Object> input) {
        String mutation = """
            mutation mobilePlatformApplicationUpdate($id: ID!, $input: MobilePlatformApplicationUpdateInput!) {
                mobilePlatformApplicationUpdate(id: $id, input: $input) {
                    mobilePlatformApplication { ... on AppleApplication { id } ... on AndroidApplication { id } }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id, "input", input))
                .map(r -> extractFromMutationResponse(r, "mobilePlatformApplicationUpdate", "mobilePlatformApplication", MobilePlatformApplication.class));
    }

    public Mono<String> deleteMobilePlatformApplication(String shop, String accessToken, String id) {
        String mutation = """
            mutation mobilePlatformApplicationDelete($id: ID!) {
                mobilePlatformApplicationDelete(id: $id) {
                    deletedMobilePlatformApplicationId
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id))
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("mobilePlatformApplicationDelete") && data.get("mobilePlatformApplicationDelete").has("deletedMobilePlatformApplicationId"))
                        return data.get("mobilePlatformApplicationDelete").get("deletedMobilePlatformApplicationId").asText();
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
