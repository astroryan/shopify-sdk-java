package io.github.astroryan.commerce.shopify.service.businessentity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.businessentity.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class BusinessEntityService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<BusinessEntity> getBusinessEntity(String shop, String accessToken, String id) {
        String query = """
            query getBusinessEntity($id: ID!) {
                businessEntity(id: $id) { id companyName address { address1 address2 city province zip countryCode } displayName }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .map(r -> extractFromResponse(r, "businessEntity", BusinessEntity.class));
    }

    /**
     * Retrieves all business entities of the shop.
     */
    public Mono<List<BusinessEntity>> getBusinessEntities(String shop, String accessToken) {
        String query = """
            query getBusinessEntities {
                businessEntities { id companyName address { address1 address2 city province zip countryCode } displayName }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(r -> {
                    try {
                        List<BusinessEntity> entities = new ArrayList<>();
                        JsonNode data = r.getData();
                        if (data != null) {
                            for (JsonNode node : data.path("businessEntities")) entities.add(objectMapper.treeToValue(node, BusinessEntity.class));
                        }
                        return entities;
                    } catch (Exception e) { throw new ShopifyApiException("Failed to parse businessEntities response", e); }
                });
    }

    /**
     * @deprecated {@code businessEntities} is no longer a paginated connection: it returns every business entity.
     *             Use {@link #getBusinessEntities(String, String)}. {@code first} and {@code after} are ignored
     *             and the returned connection has a single page without cursors.
     */
    @Deprecated
    public Mono<BusinessEntityConnection> getBusinessEntities(String shop, String accessToken, int first, String after) {
        return getBusinessEntities(shop, accessToken)
                .map(entities -> {
                    ObjectNode connection = objectMapper.createObjectNode();
                    ArrayNode edges = connection.putArray("edges");
                    for (BusinessEntity entity : entities) edges.addObject().set("node", objectMapper.valueToTree(entity));
                    connection.putObject("pageInfo").put("hasNextPage", false).put("hasPreviousPage", false);
                    return objectMapper.convertValue(connection, BusinessEntityConnection.class);
                });
    }

    private <T> T extractFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) return objectMapper.treeToValue(data.get(field), clazz);
            return null;
        } catch (Exception e) { throw new ShopifyApiException("Failed to parse " + field + " response", e); }
    }
}
