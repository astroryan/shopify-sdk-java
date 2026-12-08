package io.github.astroryan.commerce.shopify.service.giftcard;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.giftcard.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class GiftCardGraphQLService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String GIFT_CARD_FIELDS = "id balance { amount currencyCode } initialValue { amount currencyCode } lastCharacters note templateSuffix expiresOn createdAt updatedAt deactivatedAt customer { id }";

    public Mono<GiftCard> getGiftCard(String shop, String accessToken, String id) {
        String query = "query getGiftCard($id: ID!) { giftCard(id: $id) { " + GIFT_CARD_FIELDS + " } }";
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .map(r -> extractFromResponse(r, "giftCard", GiftCard.class));
    }

    public Mono<GiftCardConnection> getGiftCards(String shop, String accessToken, int first, String after, String query) {
        String gqlQuery = """
            query getGiftCards($first: Int!, $after: String, $query: String) {
                giftCards(first: $first, after: $after, query: $query) {
                    edges { node { id balance { amount currencyCode } initialValue { amount currencyCode } lastCharacters note expiresOn createdAt updatedAt deactivatedAt } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        if (query != null) variables.put("query", query);
        return graphQLClient.query(shop, accessToken, gqlQuery, variables)
                .map(r -> extractFromResponse(r, "giftCards", GiftCardConnection.class));
    }

    public Mono<Integer> getGiftCardsCount(String shop, String accessToken) {
        String query = "query { giftCardsCount { count } }";
        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("giftCardsCount")) return data.get("giftCardsCount").get("count").asInt();
                    return 0;
                });
    }

    public Mono<GiftCard> createGiftCard(String shop, String accessToken, String initialValue, String note, String customerId, String expiresOn) {
        String mutation = """
            mutation giftCardCreate($input: GiftCardCreateInput!) {
                giftCardCreate(input: $input) {
                    giftCard { id balance { amount currencyCode } initialValue { amount currencyCode } lastCharacters note expiresOn createdAt updatedAt deactivatedAt }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> input = new HashMap<>();
        input.put("initialValue", initialValue);
        if (note != null) input.put("note", note);
        if (customerId != null) input.put("customerId", customerId);
        if (expiresOn != null) input.put("expiresOn", expiresOn);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", input))
                .map(r -> extractFromMutationResponse(r, "giftCardCreate", "giftCard", GiftCard.class));
    }

    public Mono<GiftCard> updateGiftCard(String shop, String accessToken, String id, String note, String expiresOn) {
        String mutation = """
            mutation giftCardUpdate($id: ID!, $input: GiftCardUpdateInput!) {
                giftCardUpdate(id: $id, input: $input) {
                    giftCard { id note expiresOn updatedAt }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> input = new HashMap<>();
        if (note != null) input.put("note", note);
        if (expiresOn != null) input.put("expiresOn", expiresOn);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id, "input", input))
                .map(r -> extractFromMutationResponse(r, "giftCardUpdate", "giftCard", GiftCard.class));
    }

    public Mono<JsonNode> disableGiftCard(String shop, String accessToken, String id) {
        String mutation = """
            mutation giftCardDeactivate($id: ID!) {
                giftCardDeactivate(id: $id) {
                    giftCard { id enabled }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id))
                .map(r -> extractMutationResult(r, "giftCardDeactivate"));
    }

    public Mono<JsonNode> creditGiftCard(String shop, String accessToken, String id, String amount, String note) {
        String mutation = """
            mutation giftCardCredit($id: ID!, $creditInput: GiftCardCreditInput!) {
                giftCardCredit(id: $id, creditInput: $creditInput) {
                    giftCardCreditTransaction { amount { amount currencyCode } }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> creditInput = new HashMap<>();
        creditInput.put("creditAmount", Map.of("amount", amount, "currencyCode", "USD"));
        if (note != null) creditInput.put("note", note);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id, "creditInput", creditInput))
                .map(r -> extractMutationResult(r, "giftCardCredit"));
    }

    public Mono<JsonNode> debitGiftCard(String shop, String accessToken, String id, String amount, String note) {
        String mutation = """
            mutation giftCardDebit($id: ID!, $debitInput: GiftCardDebitInput!) {
                giftCardDebit(id: $id, debitInput: $debitInput) {
                    giftCardDebitTransaction { amount { amount currencyCode } }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> debitInput = new HashMap<>();
        debitInput.put("debitAmount", Map.of("amount", amount, "currencyCode", "USD"));
        if (note != null) debitInput.put("note", note);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id, "debitInput", debitInput))
                .map(r -> extractMutationResult(r, "giftCardDebit"));
    }

    /**
     * Sends the gift card notification to the recipient stored on the gift card.
     */
    public Mono<JsonNode> sendNotification(String shop, String accessToken, String id) {
        String mutation = """
            mutation giftCardSendNotificationToRecipient($id: ID!) {
                giftCardSendNotificationToRecipient(id: $id) {
                    giftCard { id }
                    userErrors { field message }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("id", id))
                .map(r -> extractMutationResult(r, "giftCardSendNotificationToRecipient"));
    }

    /**
     * @deprecated {@code giftCardSendNotificationToRecipient} takes the gift card ID only; the recipient is the
     *             one stored on the gift card. Use {@link #sendNotification(String, String, String)}.
     *             {@code email} is ignored.
     */
    @Deprecated
    public Mono<JsonNode> sendNotification(String shop, String accessToken, String id, String email) {
        return sendNotification(shop, accessToken, id);
    }

    private <T> T extractFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) return objectMapper.treeToValue(toDtoShape(data.get(field)), clazz);
            return null;
        } catch (Exception e) { throw new ShopifyApiException("Failed to parse " + field + " response", e); }
    }

    // The GiftCard DTO has the REST shape: amounts as numbers with one currency, snake_case names, customer as ID
    private JsonNode toDtoShape(JsonNode node) {
        if (node.has("edges")) {
            ObjectNode connection = node.deepCopy();
            for (JsonNode edge : connection.get("edges")) ((ObjectNode) edge).set("node", toDtoShape(edge.get("node")));
            return connection;
        }
        ObjectNode giftCard = objectMapper.createObjectNode();
        giftCard.set("id", node.get("id"));
        if (node.has("balance")) {
            giftCard.set("balance", node.get("balance").get("amount"));
            giftCard.set("currency", node.get("balance").get("currencyCode"));
        }
        if (node.has("initialValue")) giftCard.set("initial_value", node.get("initialValue").get("amount"));
        if (node.has("lastCharacters")) giftCard.set("last_characters", node.get("lastCharacters"));
        if (node.has("note")) giftCard.set("note", node.get("note"));
        if (node.has("templateSuffix")) giftCard.set("template_suffix", node.get("templateSuffix"));
        if (node.hasNonNull("expiresOn")) giftCard.put("expires_on", node.get("expiresOn").asText() + "T00:00:00Z");
        if (node.has("createdAt")) giftCard.set("created_at", node.get("createdAt"));
        if (node.has("updatedAt")) giftCard.set("updated_at", node.get("updatedAt"));
        if (node.has("deactivatedAt")) giftCard.set("disabled_at", node.get("deactivatedAt"));
        if (node.hasNonNull("customer")) giftCard.set("customer_id", node.get("customer").get("id"));
        return giftCard;
    }

    private <T> T extractFromMutationResponse(GraphQLResponse response, String mutation, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutation)) {
                JsonNode node = data.get(mutation);
                if (node.has("userErrors") && node.get("userErrors").isArray() && node.get("userErrors").size() > 0)
                    throw new ShopifyApiException("Mutation failed: " + node.get("userErrors").toString());
                if (node.has(field) && !node.get(field).isNull()) return objectMapper.treeToValue(toDtoShape(node.get(field)), clazz);
            }
            return null;
        } catch (ShopifyApiException e) { throw e; }
        catch (Exception e) { throw new ShopifyApiException("Failed to parse " + mutation + " response", e); }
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
