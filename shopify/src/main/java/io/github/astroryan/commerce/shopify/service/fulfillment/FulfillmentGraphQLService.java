package io.github.astroryan.commerce.shopify.service.fulfillment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.fulfillment.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class FulfillmentGraphQLService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<FulfillmentOrder> getFulfillmentOrder(String shop, String accessToken, String id) {
        String query = """
            query getFulfillmentOrder($id: ID!) {
                fulfillmentOrder(id: $id) {
                    id status requestStatus
                    assignedLocation { name address1 address2 city province zip countryCode phone location { id } }
                    destination { id firstName lastName company address1 address2 city province zip countryCode phone email }
                    lineItems(first: 50) { edges { node { id totalQuantity remainingQuantity sku productTitle variantTitle lineItem { id } } } }
                    fulfillments(first: 10) { edges { node { id status trackingInfo { number url company } } } }
                    createdAt updatedAt
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .map(r -> extractFromResponse(r, "fulfillmentOrder", FulfillmentOrder.class));
    }

    public Mono<FulfillmentOrderConnection> getFulfillmentOrders(String shop, String accessToken, String orderId, int first, String after) {
        String query = """
            query getFulfillmentOrders($orderId: ID!, $first: Int!, $after: String) {
                order(id: $orderId) {
                    fulfillmentOrders(first: $first, after: $after) {
                        edges { node { id status requestStatus assignedLocation { name address1 address2 city province zip countryCode phone } destination { id firstName lastName company address1 address2 city province zip countryCode phone email } createdAt updatedAt } cursor }
                        pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                    }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("orderId", orderId);
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> {
                    try {
                        JsonNode data = r.getData();
                        if (data != null && data.has("order") && data.get("order").has("fulfillmentOrders")) {
                            return objectMapper.treeToValue(data.get("order").get("fulfillmentOrders"), FulfillmentOrderConnection.class);
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse fulfillmentOrders response", e);
                    }
                });
    }

    public Mono<JsonNode> createFulfillment(String shop, String accessToken, String fulfillmentOrderId, Map<String, String> trackingInfo) {
        String mutation = """
            mutation fulfillmentCreate($fulfillment: FulfillmentInput!) {
                fulfillmentCreate(fulfillment: $fulfillment) {
                    fulfillment { id status trackingInfo { number url company } }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> lineItemsByFulfillmentOrder = Map.of("fulfillmentOrderId", fulfillmentOrderId);
        Map<String, Object> fulfillment = new HashMap<>();
        fulfillment.put("lineItemsByFulfillmentOrder", List.of(lineItemsByFulfillmentOrder));
        if (trackingInfo != null) fulfillment.put("trackingInfo", trackingInfo);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("fulfillment", fulfillment))
                .map(r -> extractMutationResult(r, "fulfillmentCreate"));
    }

    public Mono<JsonNode> cancelFulfillment(String shop, String accessToken, String id) {
        String mutation = """
            mutation fulfillmentCancel($id: ID!) {
                fulfillmentCancel(id: $id) {
                    fulfillment { id status }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id))
                .map(r -> extractMutationResult(r, "fulfillmentCancel"));
    }

    public Mono<JsonNode> updateTracking(String shop, String accessToken, String id, Map<String, String> trackingInfo) {
        String mutation = """
            mutation fulfillmentTrackingInfoUpdate($fulfillmentId: ID!, $trackingInfoInput: FulfillmentTrackingInput!) {
                fulfillmentTrackingInfoUpdate(fulfillmentId: $fulfillmentId, trackingInfoInput: $trackingInfoInput) {
                    fulfillment { id trackingInfo { number url company } }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("fulfillmentId", id);
        variables.put("trackingInfoInput", trackingInfo);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractMutationResult(r, "fulfillmentTrackingInfoUpdate"));
    }

    public Mono<JsonNode> closeFulfillmentOrder(String shop, String accessToken, String id, String message) {
        String mutation = """
            mutation fulfillmentOrderClose($id: ID!, $message: String) {
                fulfillmentOrderClose(id: $id, message: $message) {
                    fulfillmentOrder { id status }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", id);
        if (message != null) variables.put("message", message);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractMutationResult(r, "fulfillmentOrderClose"));
    }

    public Mono<JsonNode> moveFulfillmentOrder(String shop, String accessToken, String id, String newLocationId) {
        String mutation = """
            mutation fulfillmentOrderMove($id: ID!, $newLocationId: ID!) {
                fulfillmentOrderMove(id: $id, newLocationId: $newLocationId) {
                    movedFulfillmentOrder { id status }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id, "newLocationId", newLocationId))
                .map(r -> extractMutationResult(r, "fulfillmentOrderMove"));
    }

    private <T> T extractFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) {
                return objectMapper.treeToValue(data.get(field), clazz);
            }
            return null;
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse " + field + " response", e);
        }
    }

    private JsonNode extractMutationResult(GraphQLResponse response, String mutationName) {
        JsonNode data = response.getData();
        if (data != null && data.has(mutationName)) {
            JsonNode result = data.get(mutationName);
            if (result.has("userErrors") && result.get("userErrors").isArray() && result.get("userErrors").size() > 0) {
                throw new ShopifyApiException("Mutation failed: " + result.get("userErrors").toString());
            }
            return result;
        }
        return null;
    }
}
