package io.github.astroryan.commerce.shopify.service.location;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.location.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class LocationGraphQLService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String LOCATION_FIELDS = "id name isActive address { address1 address2 city zip province provinceCode country countryCode phone } createdAt updatedAt";

    public Mono<Location> getLocation(String shop, String accessToken, String id) {
        String query = "query getLocation($id: ID!) { location(id: $id) { " + LOCATION_FIELDS + " } }";
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .map(r -> extractFromResponse(r, "location", Location.class));
    }

    public Mono<LocationConnection> getLocations(String shop, String accessToken, int first, String after, String query, boolean includeInactive) {
        String gqlQuery = "query getLocations($first: Int!, $after: String, $query: String, $includeInactive: Boolean) { "
                + "locations(first: $first, after: $after, query: $query, includeInactive: $includeInactive) { "
                + "edges { node { " + LOCATION_FIELDS + " } cursor } "
                + "pageInfo { hasNextPage hasPreviousPage startCursor endCursor } } }";
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        variables.put("includeInactive", includeInactive);
        if (after != null) variables.put("after", after);
        if (query != null) variables.put("query", query);
        return graphQLClient.query(shop, accessToken, gqlQuery, variables)
                .map(r -> extractFromResponse(r, "locations", LocationConnection.class));
    }

    public Mono<Integer> getLocationsCount(String shop, String accessToken) {
        String query = """
            query { locationsCount { count } }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("locationsCount")) return data.get("locationsCount").get("count").asInt();
                    return 0;
                });
    }

    public Mono<Location> createLocation(String shop, String accessToken, String name, Map<String, String> address) {
        String mutation = "mutation locationAdd($input: LocationAddInput!) { locationAdd(input: $input) { "
                + "location { " + LOCATION_FIELDS + " } userErrors { field message } } }";
        Map<String, Object> input = new HashMap<>();
        input.put("name", name);
        if (address != null) input.put("address", address);
        return graphQLClient.query(shop, accessToken, mutation, Map.of("input", input))
                .map(r -> extractFromMutationResponse(r, "locationAdd", "location", Location.class));
    }

    public Mono<Location> updateLocation(String shop, String accessToken, String id, String name, Map<String, String> address) {
        String mutation = "mutation locationEdit($id: ID!, $input: LocationEditInput!) { locationEdit(id: $id, input: $input) { "
                + "location { " + LOCATION_FIELDS + " } userErrors { field message } } }";
        Map<String, Object> input = new HashMap<>();
        if (name != null) input.put("name", name);
        if (address != null) input.put("address", address);
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", id);
        variables.put("input", input);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractFromMutationResponse(r, "locationEdit", "location", Location.class));
    }

    public Mono<JsonNode> activateLocation(String shop, String accessToken, String id) {
        String mutation = """
            mutation locationActivate($locationId: ID!) {
                locationActivate(locationId: $locationId) {
                    location { id name isActive }
                    locationActivateUserErrors { field message code }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("locationId", id))
                .map(r -> extractMutationResult(r, "locationActivate"));
    }

    public Mono<JsonNode> deactivateLocation(String shop, String accessToken, String id, String destinationLocationId) {
        String mutation = """
            mutation locationDeactivate($locationId: ID!, $destinationLocationId: ID) {
                locationDeactivate(locationId: $locationId, destinationLocationId: $destinationLocationId) {
                    location { id name isActive }
                    locationDeactivateUserErrors { field message code }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("locationId", id);
        if (destinationLocationId != null) variables.put("destinationLocationId", destinationLocationId);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractMutationResult(r, "locationDeactivate"));
    }

    public Mono<JsonNode> deleteLocation(String shop, String accessToken, String id) {
        String mutation = """
            mutation locationDelete($locationId: ID!) {
                locationDelete(locationId: $locationId) {
                    deletedLocationId
                    locationDeleteUserErrors { field message code }
                }
            }
            """;
        return graphQLClient.query(shop, accessToken, mutation, Map.of("locationId", id))
                .map(r -> extractMutationResult(r, "locationDelete"));
    }

    private <T> T extractFromResponse(GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) {
                return objectMapper.treeToValue(toDtoShape(data.get(field)), clazz);
            }
            return null;
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse " + field + " response", e);
        }
    }

    // The Location DTO has the REST shape: a flat address with snake_case names and `active`
    private JsonNode toDtoShape(JsonNode node) {
        if (node.has("edges")) {
            ObjectNode connection = node.deepCopy();
            for (JsonNode edge : connection.get("edges")) ((ObjectNode) edge).set("node", toDtoShape(edge.get("node")));
            return connection;
        }
        ObjectNode location = objectMapper.createObjectNode();
        location.set("id", node.get("id"));
        location.set("name", node.get("name"));
        if (node.has("isActive")) location.set("active", node.get("isActive"));
        if (node.has("createdAt")) location.set("created_at", node.get("createdAt"));
        if (node.has("updatedAt")) location.set("updated_at", node.get("updatedAt"));
        JsonNode address = node.path("address");
        for (String name : new String[] {"address1", "address2", "city", "zip", "province", "country", "phone"}) {
            if (address.has(name)) location.set(name, address.get(name));
        }
        if (address.has("countryCode")) location.set("country_code", address.get("countryCode"));
        if (address.has("provinceCode")) location.set("province_code", address.get("provinceCode"));
        return location;
    }

    private <T> T extractFromMutationResponse(GraphQLResponse response, String mutation, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutation)) {
                JsonNode mutationNode = data.get(mutation);
                if (mutationNode.has("userErrors") && mutationNode.get("userErrors").isArray() && mutationNode.get("userErrors").size() > 0) {
                    throw new ShopifyApiException("Mutation failed: " + mutationNode.get("userErrors").toString());
                }
                if (mutationNode.has(field) && !mutationNode.get(field).isNull()) {
                    return objectMapper.treeToValue(toDtoShape(mutationNode.get(field)), clazz);
                }
            }
            return null;
        } catch (ShopifyApiException e) { throw e; }
        catch (Exception e) { throw new ShopifyApiException("Failed to parse " + mutation + " response", e); }
    }

    private JsonNode extractMutationResult(GraphQLResponse response, String mutationName) {
        JsonNode data = response.getData();
        if (data != null && data.has(mutationName)) {
            JsonNode result = data.get(mutationName);
            // locationActivate, locationDeactivate and locationDelete return their own user error fields
            String errorsField = mutationName + "UserErrors";
            if (result.has(errorsField) && result.get(errorsField).isArray() && result.get(errorsField).size() > 0) {
                throw new ShopifyApiException("Mutation failed: " + result.get(errorsField).toString());
            }
            return result;
        }
        return null;
    }
}
