package com.shopify.sdk.service.shop;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shopify.sdk.config.ShopifyObjectMapper;
import com.shopify.sdk.client.ShopifyGraphQLClient;
import com.shopify.sdk.client.graphql.GraphQLResponse;
import com.shopify.sdk.exception.ShopifyApiException;
import com.shopify.sdk.model.shop.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify shop information.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShopService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<Shop> getShop(String shop, String accessToken) {
        String query = """
            query {
                shop {
                    id
                    name
                    email
                    myshopifyDomain
                    primaryDomain { id host url sslEnabled }
                    currencyCode
                    currencyFormats { moneyFormat moneyWithCurrencyFormat }
                    timezoneAbbreviation
                    ianaTimezone
                    unitSystem
                    weightUnit
                    plan { displayName publicDisplayName partnerDevelopment shopifyPlus }
                    billingAddress { address1 address2 city company country countryCodeV2 phone province provinceCode zip }
                    shopAddress { address1 address2 city company country countryCodeV2 phone province provinceCode zip }
                    contactEmail
                    description
                    enabledPresentmentCurrencies
                    features { giftCards reports storefront }
                    createdAt
                    updatedAt
                }
            }
            """;

        return graphQLClient.query(shop, accessToken, query, Map.of())
                .map(this::extractShopFromResponse);
    }

    public Mono<List<ShopLocale>> getShopLocales(String shop, String accessToken) {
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
                .map(this::extractShopLocalesFromResponse);
    }

    private Shop extractShopFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("shop") && !data.get("shop").isNull()) {
                return objectMapper.treeToValue(data.get("shop"), Shop.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting shop from response", e);
            throw new ShopifyApiException("Failed to parse shop response", e);
        }
    }

    private List<ShopLocale> extractShopLocalesFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("shopLocales") && data.get("shopLocales").isArray()) {
                List<ShopLocale> locales = new ArrayList<>();
                for (JsonNode node : data.get("shopLocales")) {
                    locales.add(objectMapper.treeToValue(node, ShopLocale.class));
                }
                return locales;
            }
            return new ArrayList<>();
        } catch (Exception e) {
            log.error("Error extracting shop locales from response", e);
            throw new ShopifyApiException("Failed to parse shop locales response", e);
        }
    }
}
