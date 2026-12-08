package io.github.astroryan.commerce.shopify.service.refund;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.refund.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify refunds.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RefundService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Refund> getRefund(String shop, String accessToken, String refundId) {
        String query = """
            query getRefund($id: ID!) {
                refund(id: $id) {
                    id
                    note
                    totalRefundedSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                    refundLineItems(first: 50) {
                        edges {
                            node {
                                lineItem { id title variantTitle sku quantity }
                                quantity
                                restockType
                                restocked
                                subtotalSet { shopMoney { amount currencyCode } }
                                totalTaxSet { shopMoney { amount currencyCode } }
                            }
                        }
                    }
                    createdAt
                    updatedAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", refundId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractRefundFromResponse);
    }

    public Mono<List<Refund>> getOrderRefunds(String shop, String accessToken, String orderId) {
        String query = """
            query getOrderRefunds($id: ID!) {
                order(id: $id) {
                    refunds {
                        id
                        note
                        totalRefundedSet { shopMoney { amount currencyCode } }
                        createdAt
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", orderId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("order") && !data.get("order").isNull()) {
                            JsonNode refunds = data.get("order").get("refunds");
                            if (refunds != null && !refunds.isNull()) {
                                return objectMapper.convertValue(refunds,
                                        objectMapper.getTypeFactory().constructCollectionType(List.class, Refund.class));
                            }
                        }
                        return List.<Refund>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse order refunds", e);
                    }
                });
    }

    public Mono<Refund> createRefund(String shop, String accessToken, RefundInput input) {
        String mutation = """
            mutation refundCreate($input: RefundInput!) {
                refundCreate(input: $input) {
                    refund {
                        id
                        note
                        totalRefundedSet { shopMoney { amount currencyCode } }
                        createdAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractRefundFromMutationResponse(response, "refundCreate"));
    }

    public Mono<Map<String, Object>> calculateRefund(String shop, String accessToken, String orderId, List<RefundLineItemInput> lineItems) {
        String query = """
            query suggestedRefund($orderId: ID!, $refundLineItems: [RefundLineItemInput!]) {
                order(id: $orderId) {
                    suggestedRefund(refundLineItems: $refundLineItems) {
                        amountSet { shopMoney { amount currencyCode } }
                        subtotalSet { shopMoney { amount currencyCode } }
                        totalTaxSet { shopMoney { amount currencyCode } }
                        refundLineItems {
                            lineItem { id title }
                            quantity
                            subtotalSet { shopMoney { amount currencyCode } }
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("orderId", orderId);
        variables.put("refundLineItems", objectMapper.convertValue(lineItems,
                objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class)));

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("order") && !data.get("order").isNull()) {
                            JsonNode suggested = data.get("order").get("suggestedRefund");
                            if (suggested != null && !suggested.isNull()) {
                                return objectMapper.convertValue(suggested, Map.class);
                            }
                        }
                        return Map.<String, Object>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to calculate refund", e);
                    }
                });
    }

    private Refund extractRefundFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("refund") && !data.get("refund").isNull()) {
                return objectMapper.treeToValue(data.get("refund"), Refund.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting refund from response", e);
            throw new ShopifyApiException("Failed to parse refund response", e);
        }
    }

    private Refund extractRefundFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode result = data.get(mutationName);
                JsonNode userErrors = result.path("userErrors");
                if (userErrors.isArray() && userErrors.size() > 0) {
                    throw new ShopifyApiException("Refund mutation failed: " + userErrors);
                }
                if (result.has("refund") && !result.get("refund").isNull()) {
                    return objectMapper.treeToValue(result.get("refund"), Refund.class);
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting refund from mutation response", e);
            throw new ShopifyApiException("Failed to parse refund mutation response", e);
        }
    }
}
