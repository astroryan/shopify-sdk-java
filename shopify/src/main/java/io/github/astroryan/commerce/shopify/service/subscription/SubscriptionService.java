package io.github.astroryan.commerce.shopify.service.subscription;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.subscription.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify subscriptions (selling plans and contracts).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SubscriptionService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    // Selling Plan Group operations

    public Mono<SellingPlanGroup> getSellingPlanGroup(String shop, String accessToken, String sellingPlanGroupId) {
        String query = """
            query getSellingPlanGroup($id: ID!) {
                sellingPlanGroup(id: $id) {
                    id
                    name
                    description
                    merchantCode
                    options
                    position
                    summary
                    sellingPlans(first: 20) {
                        edges {
                            node {
                                id
                                name
                                description
                                options
                                position
                                category
                            }
                        }
                    }
                    createdAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", sellingPlanGroupId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractSellingPlanGroupFromResponse);
    }

    public Mono<List<SellingPlanGroup>> getSellingPlanGroups(String shop, String accessToken, int first) {
        String query = """
            query getSellingPlanGroups($first: Int!) {
                sellingPlanGroups(first: $first) {
                    edges {
                        node {
                            id
                            name
                            description
                            merchantCode
                            summary
                            createdAt
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("sellingPlanGroups")) {
                            JsonNode edges = data.get("sellingPlanGroups").get("edges");
                            List<Map<String, Object>> edgeList = objectMapper.convertValue(edges,
                                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
                            return edgeList.stream()
                                    .map(edge -> objectMapper.convertValue(edge.get("node"), SellingPlanGroup.class))
                                    .toList();
                        }
                        return List.<SellingPlanGroup>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse selling plan groups", e);
                    }
                });
    }

    // Subscription Contract operations

    public Mono<SubscriptionContract> getSubscriptionContract(String shop, String accessToken, String contractId) {
        String query = """
            query getSubscriptionContract($id: ID!) {
                subscriptionContract(id: $id) {
                    id
                    status
                    customer { id email firstName lastName }
                    nextBillingDate
                    billingPolicy { interval intervalCount minCycles maxCycles }
                    deliveryPolicy { interval intervalCount }
                    createdAt
                    updatedAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", contractId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractSubscriptionContractFromResponse);
    }

    public Mono<SubscriptionContract> pauseSubscriptionContract(String shop, String accessToken, String contractId) {
        String mutation = """
            mutation subscriptionContractPause($subscriptionContractId: ID!) {
                subscriptionContractPause(subscriptionContractId: $subscriptionContractId) {
                    contract {
                        id
                        status
                        updatedAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("subscriptionContractId", contractId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractContractFromMutationResponse(response, "subscriptionContractPause"));
    }

    public Mono<SubscriptionContract> activateSubscriptionContract(String shop, String accessToken, String contractId) {
        String mutation = """
            mutation subscriptionContractActivate($subscriptionContractId: ID!) {
                subscriptionContractActivate(subscriptionContractId: $subscriptionContractId) {
                    contract {
                        id
                        status
                        updatedAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("subscriptionContractId", contractId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractContractFromMutationResponse(response, "subscriptionContractActivate"));
    }

    public Mono<SubscriptionContract> cancelSubscriptionContract(String shop, String accessToken, String contractId) {
        String mutation = """
            mutation subscriptionContractCancel($subscriptionContractId: ID!) {
                subscriptionContractCancel(subscriptionContractId: $subscriptionContractId) {
                    contract {
                        id
                        status
                        updatedAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("subscriptionContractId", contractId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractContractFromMutationResponse(response, "subscriptionContractCancel"));
    }

    private SellingPlanGroup extractSellingPlanGroupFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("sellingPlanGroup") && !data.get("sellingPlanGroup").isNull()) {
                return objectMapper.treeToValue(data.get("sellingPlanGroup"), SellingPlanGroup.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting selling plan group from response", e);
            throw new ShopifyApiException("Failed to parse selling plan group response", e);
        }
    }

    private SubscriptionContract extractSubscriptionContractFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("subscriptionContract") && !data.get("subscriptionContract").isNull()) {
                return objectMapper.treeToValue(data.get("subscriptionContract"), SubscriptionContract.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting subscription contract from response", e);
            throw new ShopifyApiException("Failed to parse subscription contract response", e);
        }
    }

    private SubscriptionContract extractContractFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode result = data.get(mutationName);
                JsonNode userErrors = result.path("userErrors");
                if (userErrors.isArray() && userErrors.size() > 0) {
                    throw new ShopifyApiException("Subscription contract mutation failed: " + userErrors);
                }
                if (result.has("contract") && !result.get("contract").isNull()) {
                    return objectMapper.treeToValue(result.get("contract"), SubscriptionContract.class);
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting contract from mutation response", e);
            throw new ShopifyApiException("Failed to parse contract mutation response", e);
        }
    }
}
