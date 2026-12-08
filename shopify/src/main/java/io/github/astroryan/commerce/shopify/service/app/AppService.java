package io.github.astroryan.commerce.shopify.service.app;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.app.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify app installations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<AppInstallation> getCurrentAppInstallation(String shop, String accessToken) {
        String query = """
            query {
                currentAppInstallation {
                    id
                    app { id title description handle apiKey developerName embedded published }
                    accessScopes { handle description }
                    launchUrl
                    uninstallUrl
                }
            }
            """;

        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(this::extractCurrentAppInstallationFromResponse);
    }

    public Mono<AppInstallation> getAppInstallation(String shop, String accessToken, String appInstallationId) {
        String query = """
            query getAppInstallation($id: ID!) {
                appInstallation(id: $id) {
                    id
                    app { id title description handle apiKey developerName embedded published }
                    accessScopes { handle description }
                    launchUrl
                    uninstallUrl
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", appInstallationId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractAppInstallationFromResponse);
    }

    private AppInstallation extractCurrentAppInstallationFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("currentAppInstallation") && !data.get("currentAppInstallation").isNull()) {
                return objectMapper.treeToValue(data.get("currentAppInstallation"), AppInstallation.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting current app installation from response", e);
            throw new ShopifyApiException("Failed to parse current app installation response", e);
        }
    }

    private AppInstallation extractAppInstallationFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("appInstallation") && !data.get("appInstallation").isNull()) {
                return objectMapper.treeToValue(data.get("appInstallation"), AppInstallation.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting app installation from response", e);
            throw new ShopifyApiException("Failed to parse app installation response", e);
        }
    }
}
