package io.github.astroryan.commerce.shopify.service.discount;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.discount.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify discounts via GraphQL API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DiscountGraphQLService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    // Basic Code Discount operations

    public Mono<DiscountCodeBasic> createDiscountCodeBasic(String shop, String accessToken, DiscountCodeBasicInput input) {
        String mutation = """
            mutation discountCodeBasicCreate($basicCodeDiscount: DiscountCodeBasicInput!) {
                discountCodeBasicCreate(basicCodeDiscount: $basicCodeDiscount) {
                    codeDiscountNode {
                        id
                        codeDiscount {
                            ... on DiscountCodeBasic {
                                title
                                summary
                                status
                                usageLimit
                                asyncUsageCount
                                startsAt
                                endsAt
                                createdAt
                                updatedAt
                            }
                        }
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("basicCodeDiscount", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractDiscountCodeBasicFromMutationResponse(response, "discountCodeBasicCreate"));
    }

    public Mono<DiscountCodeBasic> updateDiscountCodeBasic(String shop, String accessToken, String discountId, DiscountCodeBasicInput input) {
        String mutation = """
            mutation discountCodeBasicUpdate($id: ID!, $basicCodeDiscount: DiscountCodeBasicInput!) {
                discountCodeBasicUpdate(id: $id, basicCodeDiscount: $basicCodeDiscount) {
                    codeDiscountNode {
                        id
                        codeDiscount {
                            ... on DiscountCodeBasic {
                                title
                                summary
                                status
                                usageLimit
                                asyncUsageCount
                                startsAt
                                endsAt
                                createdAt
                                updatedAt
                            }
                        }
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", discountId);
        variables.put("basicCodeDiscount", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractDiscountCodeBasicFromMutationResponse(response, "discountCodeBasicUpdate"));
    }

    public Mono<String> deleteDiscount(String shop, String accessToken, String discountId) {
        String mutation = """
            mutation discountCodeDelete($id: ID!) {
                discountCodeDelete(id: $id) {
                    deletedCodeDiscountId
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", discountId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("discountCodeDelete")) {
                        JsonNode result = data.get("discountCodeDelete");
                        checkUserErrors(result);
                        if (result.has("deletedCodeDiscountId")) {
                            return result.get("deletedCodeDiscountId").asText();
                        }
                    }
                    return null;
                });
    }

    public Mono<DiscountCodeBasic> activateDiscount(String shop, String accessToken, String discountId) {
        String mutation = """
            mutation discountCodeActivate($id: ID!) {
                discountCodeActivate(id: $id) {
                    codeDiscountNode {
                        id
                        codeDiscount {
                            ... on DiscountCodeBasic {
                                title
                                status
                            }
                        }
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", discountId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractDiscountCodeBasicFromMutationResponse(response, "discountCodeActivate"));
    }

    public Mono<DiscountCodeBasic> deactivateDiscount(String shop, String accessToken, String discountId) {
        String mutation = """
            mutation discountCodeDeactivate($id: ID!) {
                discountCodeDeactivate(id: $id) {
                    codeDiscountNode {
                        id
                        codeDiscount {
                            ... on DiscountCodeBasic {
                                title
                                status
                            }
                        }
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", discountId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractDiscountCodeBasicFromMutationResponse(response, "discountCodeDeactivate"));
    }

    // Automatic Discount operations

    public Mono<DiscountAutomaticBasic> createDiscountAutomaticBasic(String shop, String accessToken, DiscountCodeBasicInput input) {
        String mutation = """
            mutation discountAutomaticBasicCreate($automaticBasicDiscount: DiscountAutomaticBasicInput!) {
                discountAutomaticBasicCreate(automaticBasicDiscount: $automaticBasicDiscount) {
                    automaticDiscountNode {
                        id
                        automaticDiscount {
                            ... on DiscountAutomaticBasic {
                                title
                                summary
                                status
                                startsAt
                                endsAt
                                createdAt
                                updatedAt
                            }
                        }
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("automaticBasicDiscount", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractDiscountAutomaticBasicFromMutationResponse(response, "discountAutomaticBasicCreate"));
    }

    public Mono<DiscountAutomaticBasic> updateDiscountAutomaticBasic(String shop, String accessToken, String discountId, DiscountCodeBasicInput input) {
        String mutation = """
            mutation discountAutomaticBasicUpdate($id: ID!, $automaticBasicDiscount: DiscountAutomaticBasicInput!) {
                discountAutomaticBasicUpdate(id: $id, automaticBasicDiscount: $automaticBasicDiscount) {
                    automaticDiscountNode {
                        id
                        automaticDiscount {
                            ... on DiscountAutomaticBasic {
                                title
                                summary
                                status
                                startsAt
                                endsAt
                                createdAt
                                updatedAt
                            }
                        }
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", discountId);
        variables.put("automaticBasicDiscount", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractDiscountAutomaticBasicFromMutationResponse(response, "discountAutomaticBasicUpdate"));
    }

    public Mono<String> deleteAutomaticDiscount(String shop, String accessToken, String discountId) {
        String mutation = """
            mutation discountAutomaticDelete($id: ID!) {
                discountAutomaticDelete(id: $id) {
                    deletedAutomaticDiscountId
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", discountId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("discountAutomaticDelete")) {
                        JsonNode result = data.get("discountAutomaticDelete");
                        checkUserErrors(result);
                        if (result.has("deletedAutomaticDiscountId")) {
                            return result.get("deletedAutomaticDiscountId").asText();
                        }
                    }
                    return null;
                });
    }

    public Mono<DiscountAutomaticBasic> activateAutomaticDiscount(String shop, String accessToken, String discountId) {
        String mutation = """
            mutation discountAutomaticActivate($id: ID!) {
                discountAutomaticActivate(id: $id) {
                    automaticDiscountNode {
                        id
                        automaticDiscount {
                            ... on DiscountAutomaticBasic {
                                title
                                status
                            }
                        }
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", discountId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractDiscountAutomaticBasicFromMutationResponse(response, "discountAutomaticActivate"));
    }

    public Mono<DiscountAutomaticBasic> deactivateAutomaticDiscount(String shop, String accessToken, String discountId) {
        String mutation = """
            mutation discountAutomaticDeactivate($id: ID!) {
                discountAutomaticDeactivate(id: $id) {
                    automaticDiscountNode {
                        id
                        automaticDiscount {
                            ... on DiscountAutomaticBasic {
                                title
                                status
                            }
                        }
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", discountId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractDiscountAutomaticBasicFromMutationResponse(response, "discountAutomaticDeactivate"));
    }

    // Redeem Code operations

    public Mono<DiscountRedeemCode> addRedeemCode(String shop, String accessToken, String discountId, String code) {
        String mutation = """
            mutation discountRedeemCodeBulkAdd($discountId: ID!, $codes: [DiscountRedeemCodeInput!]!) {
                discountRedeemCodeBulkAdd(discountId: $discountId, codes: $codes) {
                    bulkCreation {
                        id
                    }
                    userErrors { field message code }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("discountId", discountId);
        variables.put("codes", java.util.List.of(Map.of("code", code)));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("discountRedeemCodeBulkAdd")) {
                        checkUserErrors(data.get("discountRedeemCodeBulkAdd"));
                    }
                    // Returns bulk creation info, not the code directly
                    return new DiscountRedeemCode();
                });
    }

    private void checkUserErrors(JsonNode result) {
        JsonNode userErrors = result.path("userErrors");
        if (userErrors.isArray() && userErrors.size() > 0) {
            throw new ShopifyApiException("Discount mutation failed: " + userErrors);
        }
    }

    private DiscountCodeBasic extractDiscountCodeBasicFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode result = data.get(mutationName);
                checkUserErrors(result);
                if (result.has("codeDiscountNode") && !result.get("codeDiscountNode").isNull()) {
                    JsonNode node = result.get("codeDiscountNode");
                    if (node.has("codeDiscount") && !node.get("codeDiscount").isNull()) {
                        return objectMapper.treeToValue(node.get("codeDiscount"), DiscountCodeBasic.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting discount code basic from mutation response", e);
            throw new ShopifyApiException("Failed to parse discount code basic mutation response", e);
        }
    }

    private DiscountAutomaticBasic extractDiscountAutomaticBasicFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode result = data.get(mutationName);
                checkUserErrors(result);
                if (result.has("automaticDiscountNode") && !result.get("automaticDiscountNode").isNull()) {
                    JsonNode node = result.get("automaticDiscountNode");
                    if (node.has("automaticDiscount") && !node.get("automaticDiscount").isNull()) {
                        return objectMapper.treeToValue(node.get("automaticDiscount"), DiscountAutomaticBasic.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting discount automatic basic from mutation response", e);
            throw new ShopifyApiException("Failed to parse discount automatic basic mutation response", e);
        }
    }
}
