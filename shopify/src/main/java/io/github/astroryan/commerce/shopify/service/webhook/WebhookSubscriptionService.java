package io.github.astroryan.commerce.shopify.service.webhook;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.webhook.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify webhook subscriptions via GraphQL API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookSubscriptionService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<WebhookSubscription> getWebhookSubscription(String shop, String accessToken, String webhookSubscriptionId) {
        String query = """
            query getWebhookSubscription($id: ID!) {
                webhookSubscription(id: $id) {
                    id
                    topic
                    format
                    callbackUrl
                    uri
                    apiVersion { handle displayName supported }
                    createdAt
                    updatedAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", webhookSubscriptionId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractWebhookSubscriptionFromResponse);
    }

    public Mono<WebhookSubscriptionConnection> getWebhookSubscriptions(String shop, String accessToken, int first, String after) {
        String query = """
            query getWebhookSubscriptions($first: Int!, $after: String) {
                webhookSubscriptions(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            topic
                            format
                            callbackUrl
                            uri
                            createdAt
                            updatedAt
                        }
                        cursor
                    }
                    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractWebhookSubscriptionConnectionFromResponse);
    }

    public Mono<WebhookSubscription> createWebhookSubscription(String shop, String accessToken, String topic, WebhookSubscriptionInput input) {
        String mutation = """
            mutation webhookSubscriptionCreate($topic: WebhookSubscriptionTopic!, $webhookSubscription: WebhookSubscriptionInput!) {
                webhookSubscriptionCreate(topic: $topic, webhookSubscription: $webhookSubscription) {
                    webhookSubscription {
                        id
                        topic
                        format
                        callbackUrl
                        uri
                        createdAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("topic", topic);
        variables.put("webhookSubscription", toInputMap(input));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractWebhookSubscriptionFromMutationResponse(response, "webhookSubscriptionCreate"));
    }

    public Mono<WebhookSubscription> updateWebhookSubscription(String shop, String accessToken, String webhookSubscriptionId, WebhookSubscriptionInput input) {
        String mutation = """
            mutation webhookSubscriptionUpdate($id: ID!, $webhookSubscription: WebhookSubscriptionInput!) {
                webhookSubscriptionUpdate(id: $id, webhookSubscription: $webhookSubscription) {
                    webhookSubscription {
                        id
                        topic
                        format
                        callbackUrl
                        uri
                        updatedAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", webhookSubscriptionId);
        variables.put("webhookSubscription", toInputMap(input));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> extractWebhookSubscriptionFromMutationResponse(response, "webhookSubscriptionUpdate"));
    }

    public Mono<String> deleteWebhookSubscription(String shop, String accessToken, String webhookSubscriptionId) {
        String mutation = """
            mutation webhookSubscriptionDelete($id: ID!) {
                webhookSubscriptionDelete(id: $id) {
                    deletedWebhookSubscriptionId
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", webhookSubscriptionId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("webhookSubscriptionDelete")) {
                        JsonNode result = data.get("webhookSubscriptionDelete");
                        checkUserErrors(result);
                        if (result.has("deletedWebhookSubscriptionId")) {
                            return result.get("deletedWebhookSubscriptionId").asText();
                        }
                    }
                    return null;
                });
    }

    // WebhookSubscriptionInput has no callbackUrl; the endpoint is sent as uri
    private Map<String, Object> toInputMap(WebhookSubscriptionInput input) {
        Map<String, Object> inputMap = objectMapper.convertValue(input, Map.class);
        Object callbackUrl = inputMap.remove("callbackUrl");
        if (callbackUrl != null) {
            inputMap.putIfAbsent("uri", callbackUrl);
        }
        return inputMap;
    }

    private WebhookSubscription extractWebhookSubscriptionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("webhookSubscription") && !data.get("webhookSubscription").isNull()) {
                return objectMapper.treeToValue(data.get("webhookSubscription"), WebhookSubscription.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting webhook subscription from response", e);
            throw new ShopifyApiException("Failed to parse webhook subscription response", e);
        }
    }

    private WebhookSubscriptionConnection extractWebhookSubscriptionConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("webhookSubscriptions") && !data.get("webhookSubscriptions").isNull()) {
                return objectMapper.treeToValue(data.get("webhookSubscriptions"), WebhookSubscriptionConnection.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting webhook subscriptions from response", e);
            throw new ShopifyApiException("Failed to parse webhook subscriptions response", e);
        }
    }

    private WebhookSubscription extractWebhookSubscriptionFromMutationResponse(GraphQLResponse response, String mutationName) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has(mutationName)) {
                JsonNode result = data.get(mutationName);
                checkUserErrors(result);
                if (result.has("webhookSubscription") && !result.get("webhookSubscription").isNull()) {
                    return objectMapper.treeToValue(result.get("webhookSubscription"), WebhookSubscription.class);
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting webhook subscription from mutation response", e);
            throw new ShopifyApiException("Failed to parse webhook subscription mutation response", e);
        }
    }

    private void checkUserErrors(JsonNode result) {
        JsonNode userErrors = result.path("userErrors");
        if (userErrors.isArray() && userErrors.size() > 0) {
            throw new ShopifyApiException("Webhook subscription mutation failed: " + userErrors);
        }
    }
}
