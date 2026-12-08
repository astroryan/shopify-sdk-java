package io.github.astroryan.commerce.shopify.service.returns;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.returns.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify returns.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReturnService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Return> getReturn(String shop, String accessToken, String returnId) {
        String query = """
            query getReturn($id: ID!) {
                return(id: $id) {
                    id
                    name
                    status
                    order { id name }
                    returnLineItems(first: 50) {
                        edges {
                            node {
                                id
                                quantity
                                returnReason
                                returnReasonDefinition { id handle name }
                                returnReasonNote
                                customerNote
                                ... on ReturnLineItem { fulfillmentLineItem { id lineItem { id title variantTitle sku } } }
                                refundableQuantity
                                refundedQuantity
                            }
                        }
                    }
                    totalQuantity
                    decline { reason note }
                    createdAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", returnId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractReturnFromResponse);
    }

    /**
     * @deprecated The Admin API has no shop-wide {@code returns} query; returns are read per order.
     *             Use {@link #getReturnsForOrder(String, String, String, int, String, String)}.
     *             This method fails without calling Shopify.
     */
    @Deprecated
    public Mono<ReturnConnection> getReturns(String shop, String accessToken, int first, String after, String query) {
        return Mono.error(new UnsupportedOperationException(
                "The Admin API has no shop-wide returns query; use getReturnsForOrder(shop, accessToken, orderId, first, after, query)"));
    }

    /**
     * Retrieves the returns of an order.
     */
    public Mono<ReturnConnection> getReturnsForOrder(String shop, String accessToken, String orderId, int first, String after, String query) {
        String gqlQuery = """
            query getReturns($orderId: ID!, $first: Int!, $after: String, $query: String) {
                order(id: $orderId) {
                    returns(first: $first, after: $after, query: $query) {
                        edges {
                            node {
                                id
                                name
                                status
                                order { id name }
                                totalQuantity
                                createdAt
                            }
                            cursor
                        }
                        pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("orderId", orderId);
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        if (query != null) variables.put("query", query);

        return graphQLClient.query(shop, accessToken, gqlQuery, variables)
                .map(this::extractReturnConnectionFromResponse);
    }

    public Mono<Return> createReturn(String shop, String accessToken, ReturnInput input) {
        String mutation = """
            mutation returnCreate($returnInput: ReturnInput!) {
                returnCreate(returnInput: $returnInput) {
                    return {
                        id
                        name
                        status
                        totalQuantity
                        createdAt
                    }
                    userErrors { field message }
                }
            }
            """;

        // ReturnInput has no notifyCustomer and its line items take returnReasonDefinitionId, not returnReason
        Map<String, Object> returnInput = objectMapper.convertValue(input, Map.class);
        returnInput.remove("notifyCustomer");
        if (returnInput.get("returnLineItems") instanceof List<?> lineItems) {
            for (Object lineItem : lineItems) {
                if (lineItem instanceof Map<?, ?> lineItemMap && lineItemMap.remove("returnReason") != null) {
                    log.warn("returnReason is no longer accepted by returnCreate and was not sent; set returnReasonDefinitionId");
                }
            }
        }

        Map<String, Object> variables = new HashMap<>();
        variables.put("returnInput", returnInput);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractReturnFromMutationResponse(response, "returnCreate"));
    }

    public Mono<Return> approveReturn(String shop, String accessToken, String returnId) {
        String mutation = """
            mutation returnApprove($input: ReturnApproveRequestInput!) {
                returnApproveRequest(input: $input) {
                    return {
                        id
                        name
                        status
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", Map.of("id", returnId));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractReturnFromMutationResponse(response, "returnApproveRequest"));
    }

    public Mono<Return> declineReturn(String shop, String accessToken, String returnId, ReturnDeclineReason reason, String note) {
        String mutation = """
            mutation returnDecline($input: ReturnDeclineRequestInput!) {
                returnDeclineRequest(input: $input) {
                    return {
                        id
                        name
                        status
                        decline { reason note }
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> input = new HashMap<>();
        input.put("id", returnId);
        input.put("declineReason", reason.name());
        if (note != null) input.put("declineNote", note);

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractReturnFromMutationResponse(response, "returnDeclineRequest"));
    }

    public Mono<Return> cancelReturn(String shop, String accessToken, String returnId) {
        String mutation = """
            mutation returnCancel($id: ID!) {
                returnCancel(id: $id) {
                    return {
                        id
                        name
                        status
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", returnId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractReturnFromMutationResponse(response, "returnCancel"));
    }

    public Mono<Return> closeReturn(String shop, String accessToken, String returnId) {
        String mutation = """
            mutation returnClose($id: ID!) {
                returnClose(id: $id) {
                    return {
                        id
                        name
                        status
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", returnId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractReturnFromMutationResponse(response, "returnClose"));
    }

    public Mono<Return> reopenReturn(String shop, String accessToken, String returnId) {
        String mutation = """
            mutation returnReopen($id: ID!) {
                returnReopen(id: $id) {
                    return {
                        id
                        name
                        status
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", returnId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractReturnFromMutationResponse(response, "returnReopen"));
    }

    private Return extractReturnFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("return") && !data.get("return").isNull()) {
                return objectMapper.treeToValue(data.get("return"), Return.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting return from response", e);
            throw new ShopifyApiException("Failed to parse return response", e);
        }
    }

    private ReturnConnection extractReturnConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.path("order").hasNonNull("returns")) {
                return objectMapper.treeToValue(data.get("order").get("returns"), ReturnConnection.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting returns from response", e);
            throw new ShopifyApiException("Failed to parse returns response", e);
        }
    }

    private Return extractReturnFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode result = data.get(mutationName);
                JsonNode userErrors = result.path("userErrors");
                if (userErrors.isArray() && userErrors.size() > 0) {
                    throw new ShopifyApiException("Return mutation failed: " + userErrors);
                }
                if (result.has("return") && !result.get("return").isNull()) {
                    return objectMapper.treeToValue(result.get("return"), Return.class);
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting return from mutation response", e);
            throw new ShopifyApiException("Failed to parse return mutation response", e);
        }
    }
}
