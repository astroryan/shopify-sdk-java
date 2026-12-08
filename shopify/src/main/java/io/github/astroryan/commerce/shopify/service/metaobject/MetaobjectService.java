package io.github.astroryan.commerce.shopify.service.metaobject;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.metaobject.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class MetaobjectService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Metaobject> getMetaobject(String shop, String accessToken, String id) {
        String query = """
            query getMetaobject($id: ID!) {
                metaobject(id: $id) {
                    id type handle displayName
                    capabilities { publishable { status } onlineStore { templateSuffix } }
                    fields { key value type }
                    updatedAt
                }
            }
            """;
        Map<String, Object> variables = Map.of("id", id);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "metaobject", Metaobject.class));
    }

    public Mono<MetaobjectConnection> getMetaobjects(String shop, String accessToken, String type, int first, String after) {
        String query = """
            query getMetaobjects($type: String!, $first: Int!, $after: String) {
                metaobjects(type: $type, first: $first, after: $after) {
                    edges { node { id type handle displayName fields { key value type } updatedAt } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("type", type);
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "metaobjects", MetaobjectConnection.class));
    }

    public Mono<Metaobject> createMetaobject(String shop, String accessToken, String type, String handle, Map<String, String> fields) {
        String mutation = """
            mutation metaobjectCreate($metaobject: MetaobjectCreateInput!) {
                metaobjectCreate(metaobject: $metaobject) {
                    metaobject { id type handle displayName fields { key value type } updatedAt }
                    userErrors { field message }
                }
            }
            """;
        List<Map<String, String>> fieldsList = fields.entrySet().stream()
                .map(e -> Map.of("key", e.getKey(), "value", e.getValue()))
                .toList();
        Map<String, Object> metaobject = new HashMap<>();
        metaobject.put("type", type);
        if (handle != null) metaobject.put("handle", handle);
        metaobject.put("fields", fieldsList);
        Map<String, Object> variables = Map.of("metaobject", metaobject);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractFromMutationResponse(r, "metaobjectCreate", "metaobject", Metaobject.class));
    }

    public Mono<Metaobject> updateMetaobject(String shop, String accessToken, String id, String handle, Map<String, String> fields) {
        String mutation = """
            mutation metaobjectUpdate($id: ID!, $metaobject: MetaobjectUpdateInput!) {
                metaobjectUpdate(id: $id, metaobject: $metaobject) {
                    metaobject { id type handle displayName fields { key value type } updatedAt }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> metaobject = new HashMap<>();
        if (handle != null) metaobject.put("handle", handle);
        if (fields != null) {
            List<Map<String, String>> fieldsList = fields.entrySet().stream()
                    .map(e -> Map.of("key", e.getKey(), "value", e.getValue()))
                    .toList();
            metaobject.put("fields", fieldsList);
        }
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", id);
        variables.put("metaobject", metaobject);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractFromMutationResponse(r, "metaobjectUpdate", "metaobject", Metaobject.class));
    }

    public Mono<String> deleteMetaobject(String shop, String accessToken, String id) {
        String mutation = """
            mutation metaobjectDelete($id: ID!) {
                metaobjectDelete(id: $id) {
                    deletedId
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> variables = Map.of("id", id);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> {
                    JsonNode data = r.getData();
                    if (data != null && data.has("metaobjectDelete")) {
                        JsonNode result = data.get("metaobjectDelete");
                        if (result.has("deletedId")) return result.get("deletedId").asText();
                    }
                    return null;
                });
    }

    public Mono<MetaobjectDefinition> getMetaobjectDefinition(String shop, String accessToken, String id) {
        String query = """
            query getMetaobjectDefinition($id: ID!) {
                metaobjectDefinition(id: $id) {
                    id type name description
                    fieldDefinitions { key name description type { name } required validations { name type value } }
                }
            }
            """;
        Map<String, Object> variables = Map.of("id", id);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> extractFromResponse(r, "metaobjectDefinition", MetaobjectDefinition.class));
    }

    public Mono<JsonNode> getMetaobjectDefinitions(String shop, String accessToken, int first, String after) {
        String query = """
            query getMetaobjectDefinitions($first: Int!, $after: String) {
                metaobjectDefinitions(first: $first, after: $after) {
                    edges { node { id type name description } cursor }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);
        return graphQLClient.query(shop, accessToken, query, variables)
                .map(r -> r.getData().get("metaobjectDefinitions"));
    }

    public Mono<MetaobjectDefinition> createMetaobjectDefinition(String shop, String accessToken, String type, String name,
                                                                   String description, List<Map<String, Object>> fieldDefinitions) {
        String mutation = """
            mutation metaobjectDefinitionCreate($definition: MetaobjectDefinitionCreateInput!) {
                metaobjectDefinitionCreate(definition: $definition) {
                    metaobjectDefinition { id type name description fieldDefinitions { key name description } }
                    userErrors { field message }
                }
            }
            """;
        Map<String, Object> definition = new HashMap<>();
        definition.put("type", type);
        definition.put("name", name);
        if (description != null) definition.put("description", description);
        definition.put("fieldDefinitions", fieldDefinitions);
        Map<String, Object> variables = Map.of("definition", definition);
        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(r -> extractFromMutationResponse(r, "metaobjectDefinitionCreate", "metaobjectDefinition", MetaobjectDefinition.class));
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

    private <T> T extractFromMutationResponse(GraphQLResponse response, String mutation, String field, Class<T> clazz) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutation)) {
                JsonNode mutationNode = data.get(mutation);
                if (mutationNode.has("userErrors")) {
                    JsonNode userErrors = mutationNode.get("userErrors");
                    if (userErrors.isArray() && userErrors.size() > 0) {
                        throw new ShopifyApiException("Mutation failed: " + userErrors.toString());
                    }
                }
                if (mutationNode.has(field) && !mutationNode.get(field).isNull()) {
                    return objectMapper.treeToValue(mutationNode.get(field), clazz);
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            throw new ShopifyApiException("Failed to parse " + mutation + " response", e);
        }
    }
}
