package io.github.astroryan.commerce.shopify.service.storefront;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.StorefrontGraphQLClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.storefront.localization.Localization;
import io.github.astroryan.commerce.shopify.model.storefront.menu.Menu;
import io.github.astroryan.commerce.shopify.model.storefront.page.StorefrontPage;
import io.github.astroryan.commerce.shopify.model.storefront.shop.StorefrontShop;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for shop and content operations via Storefront API.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StorefrontShopService {

    private final StorefrontGraphQLClient storefrontClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<StorefrontShop> getShop(String shop, String storefrontAccessToken) {
        String query = """
            query getShop {
                shop {
                    id
                    name
                    description
                    moneyFormat
                    shipsToCountries
                    primaryDomain { host url sslEnabled }
                    brand {
                        logo { image { url altText } }
                        squareLogo { image { url altText } }
                        coverImage { image { url altText } }
                        shortDescription
                        slogan
                        colors {
                            primary { background foreground }
                            secondary { background foreground }
                        }
                    }
                    paymentSettings {
                        acceptedCardBrands
                        cardVaultUrl
                        countryCode
                        currencyCode
                        enabledPresentmentCurrencies
                        supportedDigitalWallets
                    }
                    privacyPolicy { id title body handle url }
                    refundPolicy { id title body handle url }
                    shippingPolicy { id title body handle url }
                    termsOfService { id title body handle url }
                    subscriptionPolicy { id title body handle url }
                }
            }
            """;

        return storefrontClient.query(shop, storefrontAccessToken, query, Map.of())
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("shop")) {
                            JsonNode shopNode = data.get("shop");
                            if (shopNode.hasNonNull("brand")) {
                                // Brand images are MediaImage objects; the DTO holds the image itself
                                shopNode = shopNode.deepCopy();
                                ObjectNode brand = (ObjectNode) shopNode.get("brand");
                                for (String name : List.of("logo", "squareLogo", "coverImage")) {
                                    if (brand.hasNonNull(name)) {
                                        brand.set(name, brand.get(name).get("image"));
                                    }
                                }
                            }
                            return objectMapper.treeToValue(shopNode, StorefrontShop.class);
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse shop response", e);
                    }
                });
    }

    public Mono<Localization> getLocalization(String shop, String storefrontAccessToken) {
        String query = """
            query getLocalization {
                localization {
                    country {
                        isoCode name unitSystem
                        currency { isoCode name symbol }
                        market { id handle }
                    }
                    language { isoCode name endonymName }
                    market { id handle }
                    availableCountries {
                        isoCode name
                        currency { isoCode name symbol }
                        availableLanguages { isoCode name }
                    }
                    availableLanguages { isoCode name endonymName }
                }
            }
            """;

        return storefrontClient.query(shop, storefrontAccessToken, query, Map.of())
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("localization")) {
                            return objectMapper.treeToValue(data.get("localization"), Localization.class);
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse localization response", e);
                    }
                });
    }

    public Mono<Menu> getMenu(String shop, String storefrontAccessToken, String handle) {
        String query = """
            query getMenu($handle: String!) {
                menu(handle: $handle) {
                    id
                    handle
                    title
                    itemsCount
                    items {
                        id title url type resourceId tags
                        items {
                            id title url type resourceId tags
                            items {
                                id title url type resourceId tags
                            }
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("handle", handle);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("menu") && !data.get("menu").isNull()) {
                            return objectMapper.treeToValue(data.get("menu"), Menu.class);
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse menu response", e);
                    }
                });
    }

    public Mono<StorefrontPage> getPage(String shop, String storefrontAccessToken, String handle) {
        String query = """
            query getPage($handle: String!) {
                page(handle: $handle) {
                    id
                    handle
                    title
                    body
                    bodySummary
                    createdAt
                    updatedAt
                    seo { title description }
                    onlineStoreUrl
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("handle", handle);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("page") && !data.get("page").isNull()) {
                            return objectMapper.treeToValue(data.get("page"), StorefrontPage.class);
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse page response", e);
                    }
                });
    }

    public Mono<List<StorefrontPage>> getPages(String shop, String storefrontAccessToken, int first) {
        String query = """
            query getPages($first: Int!) {
                pages(first: $first) {
                    edges {
                        node {
                            id handle title bodySummary createdAt updatedAt
                            seo { title description }
                            onlineStoreUrl
                        }
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);

        return storefrontClient.query(shop, storefrontAccessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("pages")) {
                            JsonNode edges = data.get("pages").get("edges");
                            List<Map<String, Object>> edgeList = objectMapper.convertValue(edges,
                                    objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));
                            return edgeList.stream()
                                    .map(edge -> objectMapper.convertValue(edge.get("node"), StorefrontPage.class))
                                    .toList();
                        }
                        return List.<StorefrontPage>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse pages response", e);
                    }
                });
    }
}
