package io.github.astroryan.commerce.shopify.service.translation;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.translation.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify translations.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TranslationService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<TranslatableResource> getTranslatableResource(String shop, String accessToken, String resourceId, String locale) {
        String query = """
            query getTranslatableResource($resourceId: ID!, $locale: String!) {
                translatableResource(resourceId: $resourceId) {
                    resourceId
                    translatableContent {
                        key
                        value
                        digest
                        locale
                    }
                    translations(locale: $locale) {
                        key
                        value
                        locale
                        outdated
                        updatedAt
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("resourceId", resourceId);
        variables.put("locale", locale);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractTranslatableResourceFromResponse);
    }

    public Mono<List<Translation>> registerTranslations(String shop, String accessToken, String resourceId, List<TranslationInput> translations) {
        String mutation = """
            mutation translationsRegister($resourceId: ID!, $translations: [TranslationInput!]!) {
                translationsRegister(resourceId: $resourceId, translations: $translations) {
                    translations {
                        key
                        value
                        locale
                        outdated
                        updatedAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("resourceId", resourceId);
        variables.put("translations", objectMapper.convertValue(translations,
                objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class)));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("translationsRegister")) {
                            JsonNode result = data.get("translationsRegister");
                            if (result.has("translations") && !result.get("translations").isNull()) {
                                return objectMapper.convertValue(result.get("translations"),
                                        objectMapper.getTypeFactory().constructCollectionType(List.class, Translation.class));
                            }
                        }
                        return List.<Translation>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse translations", e);
                    }
                });
    }

    public Mono<Boolean> removeTranslations(String shop, String accessToken, String resourceId, List<String> translationKeys, List<String> locales) {
        String mutation = """
            mutation translationsRemove($resourceId: ID!, $translationKeys: [String!]!, $locales: [String!]!) {
                translationsRemove(resourceId: $resourceId, translationKeys: $translationKeys, locales: $locales) {
                    translations { key locale }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("resourceId", resourceId);
        variables.put("translationKeys", translationKeys);
        variables.put("locales", locales);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    return data != null && data.has("translationsRemove") &&
                           !data.get("translationsRemove").get("userErrors").elements().hasNext();
                });
    }

    public Mono<List<String>> getShopLocales(String shop, String accessToken) {
        String query = """
            query {
                shopLocales {
                    locale
                    name
                    primary
                    published
                }
            }
            """;

        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("shopLocales")) {
                            JsonNode locales = data.get("shopLocales");
                            List<Map<String, Object>> localeList = objectMapper.convertValue(locales,
                                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
                            return localeList.stream()
                                    .map(locale -> locale.get("locale").toString())
                                    .toList();
                        }
                        return List.<String>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse shop locales", e);
                    }
                });
    }

    private TranslatableResource extractTranslatableResourceFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("translatableResource") && !data.get("translatableResource").isNull()) {
                return objectMapper.treeToValue(data.get("translatableResource"), TranslatableResource.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting translatable resource from response", e);
            throw new ShopifyApiException("Failed to parse translatable resource response", e);
        }
    }
}
