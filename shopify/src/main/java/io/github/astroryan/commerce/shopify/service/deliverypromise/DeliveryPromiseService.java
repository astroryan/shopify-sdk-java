package io.github.astroryan.commerce.shopify.service.deliverypromise;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.deliverypromise.DeliveryPromiseProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class DeliveryPromiseService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Retrieves the delivery promise provider of a location.
     *
     * @param id the location ID (a delivery promise provider is identified by its location)
     */
    public Mono<DeliveryPromiseProvider> getDeliveryPromiseProvider(String shop, String accessToken, String id) {
        String query = """
            query getDeliveryPromiseProvider($locationId: ID!) {
                deliveryPromiseProvider(locationId: $locationId) { id active }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of("locationId", id))
                .map(r -> extractFromResponse(r, "deliveryPromiseProvider", DeliveryPromiseProvider.class));
    }

    /**
     * Creates or updates the delivery promise provider of a location.
     */
    public Mono<DeliveryPromiseProvider> upsertDeliveryPromiseProviderForLocation(String shop, String accessToken, String locationId, boolean active) {
        String mutation = """
            mutation deliveryPromiseProviderUpsert($locationId: ID!, $active: Boolean) {
                deliveryPromiseProviderUpsert(locationId: $locationId, active: $active) {
                    deliveryPromiseProvider { id active }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("locationId", locationId);
        variables.put("active", active);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractFromMutationResponse(r, "deliveryPromiseProviderUpsert", "deliveryPromiseProvider", DeliveryPromiseProvider.class));
    }

    /**
     * @deprecated {@code deliveryPromiseProviderUpsert} requires a location ID and has no title.
     *             Use {@link #upsertDeliveryPromiseProviderForLocation(String, String, String, boolean)}.
     *             This method fails without calling Shopify.
     */
    @Deprecated
    public Mono<DeliveryPromiseProvider> upsertDeliveryPromiseProvider(String shop, String accessToken, String title, boolean active) {
        return Mono.error(new UnsupportedOperationException(
                "deliveryPromiseProviderUpsert requires a location ID; use upsertDeliveryPromiseProviderForLocation"));
    }

    private <T> T extractFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) return objectMapper.treeToValue(data.get(field), clazz);
            return null;
        } catch (Exception e) { throw new ShopifyApiException("Failed to parse " + field + " response", e); }
    }

    private <T> T extractFromMutationResponse(GraphQLResponse response, String mutation, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutation)) {
                JsonNode node = data.get(mutation);
                if (node.has("userErrors") && node.get("userErrors").isArray() && node.get("userErrors").size() > 0)
                    throw new ShopifyApiException("Mutation failed: " + node.get("userErrors").toString());
                if (node.has(field) && !node.get(field).isNull()) return objectMapper.treeToValue(node.get(field), clazz);
            }
            return null;
        } catch (ShopifyApiException e) { throw e; }
        catch (Exception e) { throw new ShopifyApiException("Failed to parse " + mutation + " response", e); }
    }
}
