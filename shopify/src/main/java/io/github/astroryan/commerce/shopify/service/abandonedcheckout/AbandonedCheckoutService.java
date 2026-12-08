package io.github.astroryan.commerce.shopify.service.abandonedcheckout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.abandonedcheckout.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class AbandonedCheckoutService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<AbandonedCheckoutConnection> getAbandonedCheckouts(String shop, String accessToken, int first, String after, String query) {
        String gqlQuery = """
            query getAbandonedCheckouts($first: Int!, $after: String, $query: String) {
                abandonedCheckouts(first: $first, after: $after, query: $query) {
                    edges {
                        node { id abandonedCheckoutUrl createdAt updatedAt completedAt totalPriceSet { shopMoney { amount currencyCode } } }
                        cursor
                    }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        if (query != null) variables.put("query", query);
        return graphQLClient.query(shop, accessToken, gqlQuery, variables)
                .map(r -> extractFromResponse(r, "abandonedCheckouts", AbandonedCheckoutConnection.class));
    }

    public Mono<Integer> getAbandonedCheckoutsCount(String shop, String accessToken) {
        String query = """
            query { abandonedCheckoutsCount { count } }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("abandonedCheckoutsCount")) {
                        return data.get("abandonedCheckoutsCount").get("count").asInt();
                    }
                    return 0;
                });
    }

    private static final String ABANDONED_CHECKOUT_FIELDS = "id abandonedCheckoutUrl createdAt updatedAt completedAt totalPriceSet { shopMoney { amount currencyCode } } customer { id } lineItems(first: 50) { edges { node { id title quantity sku variantTitle } } }";

    public Mono<Abandonment> getAbandonment(String shop, String accessToken, String id) {
        String query = "query getAbandonment($id: ID!) { abandonment(id: $id) { id abandonedCheckoutPayload { " + ABANDONED_CHECKOUT_FIELDS + " } abandonmentType createdAt } }";
        Map<String, Object> variables = Map.of("id", id);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "abandonment", Abandonment.class));
    }

    public Mono<Abandonment> getAbandonmentByCheckoutId(String shop, String accessToken, String checkoutId) {
        String query = "query getAbandonmentByCheckoutId($abandonedCheckoutId: ID!) { abandonmentByAbandonedCheckoutId(abandonedCheckoutId: $abandonedCheckoutId) { id abandonedCheckoutPayload { " + ABANDONED_CHECKOUT_FIELDS + " } abandonmentType createdAt } }";
        Map<String, Object> variables = Map.of("abandonedCheckoutId", checkoutId);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "abandonmentByAbandonedCheckoutId", Abandonment.class));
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
}
