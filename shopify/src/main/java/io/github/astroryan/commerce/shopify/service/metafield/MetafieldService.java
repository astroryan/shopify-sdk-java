package io.github.astroryan.commerce.shopify.service.metafield;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.ShopifyRestClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.metafield.Metafield;
import io.github.astroryan.commerce.shopify.model.metafield.MetafieldType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@Service
@RequiredArgsConstructor
public class MetafieldService {
    
    private final ShopifyGraphQLClient graphQLClient;
    private final ShopifyRestClient restClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;
    
    private static final String METAFIELDS_QUERY = """
        query getMetafields($first: Int, $after: String, $namespace: String, $owner: ID!) {
            node(id: $owner) {
                ... on HasMetafields {
                    metafields(first: $first, after: $after, namespace: $namespace) {
                        edges {
                            cursor
                            node {
                                id
                                namespace
                                key
                                value
                                type
                                description
                                createdAt
                                updatedAt
                            }
                        }
                        pageInfo {
                            hasNextPage
                            hasPreviousPage
                            startCursor
                            endCursor
                        }
                    }
                }
            }
        }
        """;
    
    private static final String CREATE_METAFIELD_MUTATION = """
        mutation metafieldSet($metafields: [MetafieldsSetInput!]!) {
            metafieldsSet(metafields: $metafields) {
                metafields {
                    id
                    namespace
                    key
                    value
                    type
                    description
                    createdAt
                    updatedAt
                }
                userErrors {
                    field
                    message
                }
            }
        }
        """;
    
    private static final String DELETE_METAFIELD_MUTATION = """
        mutation metafieldsDelete($metafields: [MetafieldIdentifierInput!]!) {
            metafieldsDelete(metafields: $metafields) {
                deletedMetafields {
                    ownerId
                    namespace
                    key
                }
                userErrors {
                    field
                    message
                }
            }
        }
        """;

    private static final String METAFIELD_IDENTIFIER_QUERY = """
        query getMetafieldIdentifier($id: ID!) {
            node(id: $id) {
                ... on Metafield {
                    namespace
                    key
                    owner {
                        ... on Node {
                            id
                        }
                    }
                }
            }
        }
        """;

    public Mono<List<Metafield>> getMetafields(String shop, String accessToken, String ownerId, String namespace, Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first != null ? first : 50);
        if (after != null) {
            variables.put("after", after);
        }
        if (namespace != null) {
            variables.put("namespace", namespace);
        }
        variables.put("owner", ownerId);

        return graphQLClient.query(shop, accessToken, METAFIELDS_QUERY, variables)
            .map(response -> {
                try {
                    List<JsonNode> nodes = new ArrayList<>();
                    for (JsonNode edge : response.getData().path("node").path("metafields").path("edges")) {
                        nodes.add(edge.get("node"));
                    }
                    return objectMapper.convertValue(nodes,
                        objectMapper.getTypeFactory().constructCollectionType(List.class, Metafield.class));
                } catch (Exception e) {
                    log.error("Failed to parse metafields response", e);
                    throw new RuntimeException("Failed to parse metafields response", e);
                }
            });
    }
    
    public Mono<List<Metafield>> createMetafields(String shop, String accessToken, List<MetafieldInput> metafields) {
        Map<String, Object> variables = Map.of("metafields", metafields);
        
        return graphQLClient.query(shop, accessToken, CREATE_METAFIELD_MUTATION, variables)
            .map(response -> {
                try {
                    var payload = response.getData().get("metafieldsSet");
                    checkUserErrors(payload);
                    var data = payload.get("metafields");
                    return objectMapper.convertValue(data,
                        objectMapper.getTypeFactory().constructCollectionType(List.class, Metafield.class));
                } catch (ShopifyApiException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Failed to parse create metafields response", e);
                    throw new RuntimeException("Failed to parse create metafields response", e);
                }
            });
    }
    
    /**
     * Deletes a metafield identified by its owner, namespace and key.
     *
     * @return true when Shopify reports the metafield as deleted
     */
    public Mono<Boolean> deleteMetafield(String shop, String accessToken, String ownerId, String namespace, String key) {
        Map<String, Object> identifier = Map.of("ownerId", ownerId, "namespace", namespace, "key", key);
        Map<String, Object> variables = Map.of("metafields", List.of(identifier));

        return graphQLClient.query(shop, accessToken, DELETE_METAFIELD_MUTATION, variables)
            .map(response -> {
                try {
                    var payload = response.getData().get("metafieldsDelete");
                    checkUserErrors(payload);
                    var deleted = payload.path("deletedMetafields");
                    return deleted.isArray() && deleted.size() > 0 && !deleted.get(0).isNull();
                } catch (ShopifyApiException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Failed to parse delete metafield response", e);
                    throw new RuntimeException("Failed to parse delete metafield response", e);
                }
            });
    }

    private void checkUserErrors(JsonNode payload) {
        JsonNode userErrors = payload.path("userErrors");
        if (userErrors.isArray() && userErrors.size() > 0) {
            throw new ShopifyApiException("Metafield mutation failed: " + userErrors);
        }
    }

    /**
     * @deprecated {@code metafieldDelete} no longer exists; metafields are deleted by owner, namespace and key.
     *             Use {@link #deleteMetafield(String, String, String, String, String)}.
     *             This method first reads the identifier of the metafield, then deletes it.
     */
    @Deprecated
    public Mono<String> deleteMetafield(String shop, String accessToken, String metafieldId) {
        Map<String, Object> variables = Map.of("id", metafieldId);

        return graphQLClient.query(shop, accessToken, METAFIELD_IDENTIFIER_QUERY, variables)
            .flatMap(response -> {
                JsonNode metafield = response.getData().path("node");
                if (!metafield.hasNonNull("key")) {
                    return Mono.error(new RuntimeException("Metafield not found: " + metafieldId));
                }
                return deleteMetafield(shop, accessToken, metafield.path("owner").path("id").asText(),
                    metafield.path("namespace").asText(), metafield.path("key").asText());
            })
            .map(deleted -> metafieldId);
    }
    
    // REST API methods for legacy support
    
    public Mono<List<Metafield>> getMetafieldsRest(String shop, String accessToken, String resourceType, String resourceId) {
        String endpoint = "/" + resourceType + "/" + resourceId + "/metafields.json";
        
        return restClient.get(shop, accessToken, endpoint)
            .map(response -> {
                try {
                    var data = response.get("metafields");
                    return objectMapper.convertValue(data,
                        objectMapper.getTypeFactory().constructCollectionType(List.class, Metafield.class));
                } catch (Exception e) {
                    log.error("Failed to parse metafields REST response", e);
                    throw new RuntimeException("Failed to parse metafields REST response", e);
                }
            });
    }
    
    public Mono<Metafield> getMetafieldRest(String shop, String accessToken, String metafieldId) {
        String endpoint = "/metafields/" + metafieldId + ".json";
        
        return restClient.get(shop, accessToken, endpoint)
            .map(response -> {
                try {
                    var data = response.get("metafield");
                    return objectMapper.convertValue(data, Metafield.class);
                } catch (Exception e) {
                    log.error("Failed to parse metafield REST response", e);
                    throw new RuntimeException("Failed to parse metafield REST response", e);
                }
            });
    }
    
    public Mono<Metafield> createMetafieldRest(String shop, String accessToken, String resourceType, String resourceId, MetafieldCreateRequest metafield) {
        String endpoint = "/" + resourceType + "/" + resourceId + "/metafields.json";
        
        return restClient.post(shop, accessToken, endpoint, Map.of("metafield", metafield))
            .map(response -> {
                try {
                    var data = response.get("metafield");
                    return objectMapper.convertValue(data, Metafield.class);
                } catch (Exception e) {
                    log.error("Failed to parse create metafield REST response", e);
                    throw new RuntimeException("Failed to parse create metafield REST response", e);
                }
            });
    }
    
    public Mono<Metafield> updateMetafieldRest(String shop, String accessToken, String metafieldId, MetafieldUpdateRequest metafield) {
        String endpoint = "/metafields/" + metafieldId + ".json";

        return restClient.put(shop, accessToken, endpoint, Map.of("metafield", metafield))
            .map(response -> {
                try {
                    var data = response.get("metafield");
                    return objectMapper.convertValue(data, Metafield.class);
                } catch (Exception e) {
                    log.error("Failed to parse update metafield REST response", e);
                    throw new RuntimeException("Failed to parse update metafield REST response", e);
                }
            });
    }
    
    public Mono<Void> deleteMetafieldRest(String shop, String accessToken, String metafieldId) {
        String endpoint = "/metafields/" + metafieldId + ".json";
        
        return restClient.delete(shop, accessToken, endpoint)
            .then();
    }
    
    // Shop-level metafields
    
    public Mono<List<Metafield>> getShopMetafields(String shop, String accessToken, String namespace) {
        String endpoint = "/metafields.json";
        Map<String, Object> params = namespace != null ? Map.of("namespace", namespace) : Map.of();
        
        return restClient.get(shop, accessToken, endpoint, params)
            .map(response -> {
                try {
                    var data = response.get("metafields");
                    return objectMapper.convertValue(data,
                        objectMapper.getTypeFactory().constructCollectionType(List.class, Metafield.class));
                } catch (Exception e) {
                    log.error("Failed to parse shop metafields response", e);
                    throw new RuntimeException("Failed to parse shop metafields response", e);
                }
            });
    }
    
    public Mono<Metafield> createShopMetafield(String shop, String accessToken, MetafieldCreateRequest metafield) {
        String endpoint = "/metafields.json";
        
        return restClient.post(shop, accessToken, endpoint, Map.of("metafield", metafield))
            .map(response -> {
                try {
                    var data = response.get("metafield");
                    return objectMapper.convertValue(data, Metafield.class);
                } catch (Exception e) {
                    log.error("Failed to parse create shop metafield response", e);
                    throw new RuntimeException("Failed to parse create shop metafield response", e);
                }
            });
    }
    
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class MetafieldInput {
        private String ownerId;
        private String namespace;
        private String key;
        private String value;
        private MetafieldType type;
        /**
         * @deprecated Not a field of MetafieldsSetInput; it is not sent.
         */
        @Deprecated
        @JsonIgnore
        private String description;
    }
    
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    public static class MetafieldCreateRequest {
        private String namespace;
        private String key;
        private String value;
        private String type;
        private String description;
    }
    
    @lombok.Data
    @lombok.NoArgsConstructor
    @lombok.AllArgsConstructor
    @lombok.Builder
    public static class MetafieldUpdateRequest {
        private String namespace;
        private String key;
        private String value;
        private String type;
        private String description;
    }
}