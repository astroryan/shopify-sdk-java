package io.github.astroryan.commerce.shopify.service.storecredit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.storecredit.StoreCreditAccount;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class StoreCreditService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves the store credit account of a customer. A customer has one account per currency;
     * this returns the first one.
     */
    public Mono<StoreCreditAccount> getStoreCreditAccount(String shop, String accessToken, String customerId) {
        String query = """
            query getStoreCreditAccount($customerId: ID!) {
                customer(id: $customerId) {
                    storeCreditAccounts(first: 1) { nodes { id balance { amount currencyCode } createdAt } }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of("customerId", customerId))
                .flatMap(r -> {
                    try {
                        JsonNode data = r.getData();
                        JsonNode account = data == null ? null : data.path("customer").path("storeCreditAccounts").path("nodes").get(0);
                        if (account != null && !account.isNull()) {
                            return Mono.just(objectMapper.treeToValue(account, StoreCreditAccount.class));
                        }
                        return Mono.empty();
                    } catch (Exception e) { return Mono.error(new ShopifyApiException("Failed to parse storeCreditAccount response", e)); }
                });
    }

    public Mono<JsonNode> creditStoreCredit(String shop, String accessToken, String customerId, Map<String, String> amount) {
        String mutation = """
            mutation storeCreditAccountCredit($id: ID!, $creditInput: StoreCreditAccountCreditInput!) {
                storeCreditAccountCredit(id: $id, creditInput: $creditInput) {
                    storeCreditAccountTransaction { amount { amount currencyCode } }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", customerId, "creditInput", Map.of("creditAmount", amount)))
                .map(r -> extractMutationResult(r, "storeCreditAccountCredit"));
    }

    public Mono<JsonNode> debitStoreCredit(String shop, String accessToken, String customerId, Map<String, String> amount) {
        String mutation = """
            mutation storeCreditAccountDebit($id: ID!, $debitInput: StoreCreditAccountDebitInput!) {
                storeCreditAccountDebit(id: $id, debitInput: $debitInput) {
                    storeCreditAccountTransaction { amount { amount currencyCode } }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", customerId, "debitInput", Map.of("debitAmount", amount)))
                .map(r -> extractMutationResult(r, "storeCreditAccountDebit"));
    }

    private JsonNode extractMutationResult(GraphQLResponse response, String mutationName) {
        JsonNode data = response.getData();
        if (data != null && data.has(mutationName)) {
            JsonNode result = data.get(mutationName);
            if (result.has("userErrors") && result.get("userErrors").isArray() && result.get("userErrors").size() > 0)
                throw new ShopifyApiException("Mutation failed: " + result.get("userErrors").toString());
            return result;
        }
        return null;
    }
}
