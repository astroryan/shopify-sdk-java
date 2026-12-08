package io.github.astroryan.commerce.shopify.service.transaction;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.transaction.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify transactions.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransactionService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<List<Transaction>> getOrderTransactions(String shop, String accessToken, String orderId) {
        String query = """
            query getOrderTransactions($id: ID!) {
                order(id: $id) {
                    transactions(first: 50) {
                        id
                        kind
                        status
                        gateway
                        amountSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                        fees { id amount { amount currencyCode } type rate rateName }
                        test
                        errorCode
                        parentTransaction { id kind }
                        processedAt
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
                            JsonNode transactions = data.get("order").get("transactions");
                            if (transactions != null && !transactions.isNull()) {
                                return objectMapper.convertValue(transactions,
                                        objectMapper.getTypeFactory().constructCollectionType(List.class, Transaction.class));
                            }
                        }
                        return List.<Transaction>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse transactions", e);
                    }
                });
    }

    public Mono<Transaction> captureTransaction(String shop, String accessToken, String orderId, String parentTransactionId, String amount) {
        String mutation = """
            mutation orderCapture($input: OrderCaptureInput!) {
                orderCapture(input: $input) {
                    transaction {
                        id
                        kind
                        status
                        amountSet { shopMoney { amount currencyCode } }
                        processedAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> input = new HashMap<>();
        input.put("id", orderId);
        input.put("parentTransactionId", parentTransactionId);
        if (amount != null) input.put("amount", amount);

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractTransactionFromMutationResponse(response, "orderCapture"));
    }

    private Transaction extractTransactionFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode result = data.get(mutationName);
                JsonNode userErrors = result.path("userErrors");
                if (userErrors.isArray() && userErrors.size() > 0) {
                    throw new ShopifyApiException("Transaction mutation failed: " + userErrors);
                }
                if (result.has("transaction") && !result.get("transaction").isNull()) {
                    return objectMapper.treeToValue(result.get("transaction"), Transaction.class);
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting transaction from mutation response", e);
            throw new ShopifyApiException("Failed to parse transaction mutation response", e);
        }
    }
}
