package com.shopify.sdk.service.validation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopify.sdk.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.shopify.sdk.client.ShopifyGraphQLClient;
import com.shopify.sdk.exception.ShopifyApiException;
import com.shopify.sdk.model.validation.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class ValidationService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Validation> getValidation(String shop, String accessToken, String id) {
        String query = """
            query getValidation($id: ID!) {
                validation(id: $id) { id title blockOnFailure shopifyFunction { id app { title } } }
            }
            """;
        return graphQLClient.query(shop, accessToken, query, Map.of("id", id))
                .map(r -> extractFromResponse(r, "validation", Validation.class));
    }

    public Mono<ValidationConnection> getValidations(String shop, String accessToken, int first, String after) {
        String query = """
            query getValidations($first: Int!, $after: String) {
                validations(first: $first, after: $after) {
                    edges { node { id title blockOnFailure shopifyFunction { id app { title } } } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "validations", ValidationConnection.class));
    }

    private <T> T extractFromResponse(com.shopify.sdk.client.graphql.GraphQLResponse response, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(field) && !data.get(field).isNull()) return objectMapper.treeToValue(toDtoShape(data.get(field)), clazz);
            return null;
        } catch (Exception e) { throw new ShopifyApiException("Failed to parse " + field + " response", e); }
    }

    // The Validation DTO holds the function ID and app name, which the API returns under shopifyFunction
    private JsonNode toDtoShape(JsonNode node) {
        ObjectNode copy = node.deepCopy();
        if (copy.has("edges")) {
            for (JsonNode edge : copy.get("edges")) ((ObjectNode) edge).set("node", toDtoShape(edge.get("node")));
            return copy;
        }
        JsonNode function = copy.remove("shopifyFunction");
        if (function != null) {
            copy.set("functionId", function.get("id"));
            copy.set("appName", function.path("app").get("title"));
        }
        return copy;
    }
}
