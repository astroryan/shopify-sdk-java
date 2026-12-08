package io.github.astroryan.commerce.shopify.service.publication;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.publication.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify publications (sales channels).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PublicationService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Publication> getPublication(String shop, String accessToken, String publicationId) {
        String query = """
            query getPublication($id: ID!) {
                publication(id: $id) {
                    id
                    name
                    supportsFuturePublishing
                    app { id title }
                    catalog { id title }
                    createdAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", publicationId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractPublicationFromResponse);
    }

    public Mono<PublicationConnection> getPublications(String shop, String accessToken, int first, String after) {
        String query = """
            query getPublications($first: Int!, $after: String) {
                publications(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            name
                            supportsFuturePublishing
                            app { id title }
                            catalog { id title }
                            createdAt
                        }
                        cursor
                    }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) variables.put("after", after);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractPublicationConnectionFromResponse);
    }

    public Mono<Boolean> publishResource(String shop, String accessToken, String resourceId, List<String> publicationIds) {
        String mutation = """
            mutation publishablePublish($id: ID!, $input: [PublicationInput!]!) {
                publishablePublish(id: $id, input: $input) {
                    publishable { availablePublicationsCount { count } }
                    userErrors { field message }
                }
            }
            """;

        List<Map<String, String>> publications = publicationIds.stream()
                .map(pubId -> Map.of("publicationId", pubId))
                .toList();

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", resourceId);
        variables.put("input", publications);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    return data != null && data.has("publishablePublish") &&
                           !data.get("publishablePublish").get("userErrors").elements().hasNext();
                });
    }

    public Mono<Boolean> unpublishResource(String shop, String accessToken, String resourceId, List<String> publicationIds) {
        String mutation = """
            mutation publishableUnpublish($id: ID!, $input: [PublicationInput!]!) {
                publishableUnpublish(id: $id, input: $input) {
                    publishable { availablePublicationsCount { count } }
                    userErrors { field message }
                }
            }
            """;

        List<Map<String, String>> publications = publicationIds.stream()
                .map(pubId -> Map.of("publicationId", pubId))
                .toList();

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", resourceId);
        variables.put("input", publications);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    return data != null && data.has("publishableUnpublish") &&
                           !data.get("publishableUnpublish").get("userErrors").elements().hasNext();
                });
    }

    private Publication extractPublicationFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("publication") && !data.get("publication").isNull()) {
                return objectMapper.treeToValue(data.get("publication"), Publication.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting publication from response", e);
            throw new ShopifyApiException("Failed to parse publication response", e);
        }
    }

    private PublicationConnection extractPublicationConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("publications") && !data.get("publications").isNull()) {
                return objectMapper.treeToValue(data.get("publications"), PublicationConnection.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting publications from response", e);
            throw new ShopifyApiException("Failed to parse publications response", e);
        }
    }
}
