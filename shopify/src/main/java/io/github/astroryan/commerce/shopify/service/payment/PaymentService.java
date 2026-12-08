package io.github.astroryan.commerce.shopify.service.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.payment.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify Payments account information.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PaymentService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<ShopifyPaymentsAccount> getShopifyPaymentsAccount(String shop, String accessToken) {
        String query = """
            query {
                shopifyPaymentsAccount {
                    id
                    activated
                    country
                    onboardable
                    chargeStatementDescriptor
                    chargeStatementDescriptors { default prefix }
                    defaultCurrency
                    payoutStatementDescriptor
                    payoutSchedule { interval monthlyAnchor weeklyAnchor }
                    balance { amount currencyCode }
                }
            }
            """;

        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(this::extractPaymentsAccountFromResponse);
    }

    public Mono<PayoutConnection> getPayouts(String shop, String accessToken, int first, String after) {
        String query = """
            query getPayouts($first: Int!, $after: String) {
                shopifyPaymentsAccount {
                    payouts(first: $first, after: $after) {
                        edges {
                            node {
                                id
                                issuedAt
                                net { amount currencyCode }
                                gross { amount currencyCode }
                                status
                                transactionType
                            }
                            cursor
                        }
                        pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractPayoutConnectionFromResponse);
    }

    public Mono<PaymentDisputeConnection> getDisputes(String shop, String accessToken, int first, String after) {
        String query = """
            query getDisputes($first: Int!, $after: String) {
                shopifyPaymentsAccount {
                    disputes(first: $first, after: $after) {
                        edges {
                            node {
                                id
                                amount { amount currencyCode }
                                evidenceDueBy
                                evidenceSentOn
                                finalizedOn
                                initiatedAt
                                reasonDetails { reason networkReasonCode }
                                status
                                type
                            }
                            cursor
                        }
                        pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractDisputeConnectionFromResponse);
    }

    private ShopifyPaymentsAccount extractPaymentsAccountFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("shopifyPaymentsAccount") && !data.get("shopifyPaymentsAccount").isNull()) {
                return objectMapper.treeToValue(data.get("shopifyPaymentsAccount"), ShopifyPaymentsAccount.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting Shopify Payments account from response", e);
            throw new ShopifyApiException("Failed to parse Shopify Payments account response", e);
        }
    }

    private PayoutConnection extractPayoutConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("shopifyPaymentsAccount")) {
                JsonNode account = data.get("shopifyPaymentsAccount");
                if (account.has("payouts") && !account.get("payouts").isNull()) {
                    return objectMapper.treeToValue(account.get("payouts"), PayoutConnection.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting payouts from response", e);
            throw new ShopifyApiException("Failed to parse payouts response", e);
        }
    }

    private PaymentDisputeConnection extractDisputeConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("shopifyPaymentsAccount")) {
                JsonNode account = data.get("shopifyPaymentsAccount");
                if (account.has("disputes") && !account.get("disputes").isNull()) {
                    return objectMapper.treeToValue(account.get("disputes"), PaymentDisputeConnection.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting disputes from response", e);
            throw new ShopifyApiException("Failed to parse disputes response", e);
        }
    }
}
