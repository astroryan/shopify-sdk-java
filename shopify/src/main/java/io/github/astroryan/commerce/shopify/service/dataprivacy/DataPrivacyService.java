package io.github.astroryan.commerce.shopify.service.dataprivacy;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DataPrivacyService {

    private final ShopifyGraphQLClient graphQLClient;

    public Mono<JsonNode> requestCustomerDataErasure(String shop, String accessToken, String customerId) {
        String mutation = """
            mutation customerRequestDataErasure($customerId: ID!) {
                customerRequestDataErasure(customerId: $customerId) {
                    customerId
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("customerId", customerId))
                .map(r -> extractMutationResult(r, "customerRequestDataErasure"));
    }

    public Mono<JsonNode> cancelCustomerDataErasure(String shop, String accessToken, String customerId) {
        String mutation = """
            mutation customerCancelDataErasure($customerId: ID!) {
                customerCancelDataErasure(customerId: $customerId) {
                    customerId
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("customerId", customerId))
                .map(r -> extractMutationResult(r, "customerCancelDataErasure"));
    }

    /**
     * Opts a customer out of data sale by email address.
     */
    public Mono<JsonNode> dataSaleOptOutByEmail(String shop, String accessToken, String email) {
        String mutation = """
            mutation dataSaleOptOut($email: String!) {
                dataSaleOptOut(email: $email) {
                    customerId
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("email", email))
                .map(r -> extractMutationResult(r, "dataSaleOptOut"));
    }

    /**
     * @deprecated {@code dataSaleOptOut} takes the customer's email address, not the customer ID.
     *             Use {@link #dataSaleOptOutByEmail(String, String, String)}.
     *             This method first reads the customer's email address.
     */
    @Deprecated
    public Mono<JsonNode> dataSaleOptOut(String shop, String accessToken, String customerId) {
        String query = "query getCustomerEmail($id: ID!) { customer(id: $id) { defaultEmailAddress { emailAddress } } }";
        return graphQLClient.query(shop, accessToken, query, Map.of("id", customerId))
                .flatMap(r -> {
                    JsonNode data = r.getData();
                    JsonNode email = data == null ? null : data.path("customer").path("defaultEmailAddress").get("emailAddress");
                    if (email == null || email.isNull())
                        return Mono.error(new ShopifyApiException("Customer has no email address: " + customerId));
                    return dataSaleOptOutByEmail(shop, accessToken, email.asText());
                });
    }

    private JsonNode extractMutationResult(io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse response, String mutationName) {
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
