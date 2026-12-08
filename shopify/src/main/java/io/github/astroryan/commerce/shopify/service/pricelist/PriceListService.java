package io.github.astroryan.commerce.shopify.service.pricelist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.pricelist.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for managing Shopify price lists (B2B pricing).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PriceListService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    public Mono<PriceList> getPriceList(String shop, String accessToken, String priceListId) {
        String query = """
            query getPriceList($id: ID!) {
                priceList(id: $id) {
                    id
                    name
                    currency
                    fixedPricesCount
                    parent {
                        adjustment {
                            type
                            value
                        }
                        settings {
                            compareAtMode
                        }
                    }
                    createdAt
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", priceListId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(this::extractPriceListFromResponse);
    }

    public Mono<PriceListConnection> getPriceLists(String shop, String accessToken, int first, String after) {
        String query = """
            query getPriceLists($first: Int!, $after: String) {
                priceLists(first: $first, after: $after) {
                    edges {
                        node {
                            id
                            name
                            currency
                            fixedPricesCount
                            createdAt
                        }
                        cursor
                    }
                    pageInfo {
                        hasNextPage
                        hasPreviousPage
                        startCursor
                        endCursor
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("priceLists")) {
                            return objectMapper.treeToValue(data.get("priceLists"), PriceListConnection.class);
                        }
                        return new PriceListConnection();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse price lists response", e);
                    }
                });
    }

    public Mono<PriceList> createPriceList(String shop, String accessToken, PriceListInput input) {
        String mutation = """
            mutation priceListCreate($input: PriceListCreateInput!) {
                priceListCreate(input: $input) {
                    priceList {
                        id
                        name
                        currency
                        fixedPricesCount
                        parent {
                            adjustment {
                                type
                                value
                            }
                            settings {
                                compareAtMode
                            }
                        }
                        createdAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("input", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("priceListCreate")) {
                            JsonNode result = data.get("priceListCreate");
                            if (result.has("priceList") && !result.get("priceList").isNull()) {
                                return objectMapper.treeToValue(result.get("priceList"), PriceList.class);
                            }
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse price list create response", e);
                    }
                });
    }

    public Mono<PriceList> updatePriceList(String shop, String accessToken, String priceListId, PriceListInput input) {
        String mutation = """
            mutation priceListUpdate($id: ID!, $input: PriceListUpdateInput!) {
                priceListUpdate(id: $id, input: $input) {
                    priceList {
                        id
                        name
                        currency
                        fixedPricesCount
                        parent {
                            adjustment {
                                type
                                value
                            }
                            settings {
                                compareAtMode
                            }
                        }
                        createdAt
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", priceListId);
        variables.put("input", objectMapper.convertValue(input, Map.class));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("priceListUpdate")) {
                            JsonNode result = data.get("priceListUpdate");
                            if (result.has("priceList") && !result.get("priceList").isNull()) {
                                return objectMapper.treeToValue(result.get("priceList"), PriceList.class);
                            }
                        }
                        return null;
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse price list update response", e);
                    }
                });
    }

    public Mono<Boolean> deletePriceList(String shop, String accessToken, String priceListId) {
        String mutation = """
            mutation priceListDelete($id: ID!) {
                priceListDelete(id: $id) {
                    deletedId
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", priceListId);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    return data != null && data.has("priceListDelete") &&
                           data.get("priceListDelete").has("deletedId") &&
                           !data.get("priceListDelete").get("deletedId").isNull();
                });
    }

    public Mono<List<PriceListPrice>> addFixedPrices(String shop, String accessToken, String priceListId, List<PriceListPriceInput> prices) {
        String mutation = """
            mutation priceListFixedPricesAdd($priceListId: ID!, $prices: [PriceListPriceInput!]!) {
                priceListFixedPricesAdd(priceListId: $priceListId, prices: $prices) {
                    prices {
                        price {
                            amount
                            currencyCode
                        }
                        compareAtPrice {
                            amount
                            currencyCode
                        }
                        originType
                        variant {
                            id
                            title
                            sku
                        }
                    }
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("priceListId", priceListId);
        variables.put("prices", objectMapper.convertValue(prices,
                objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class)));

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("priceListFixedPricesAdd")) {
                            JsonNode result = data.get("priceListFixedPricesAdd");
                            if (result.has("prices") && !result.get("prices").isNull()) {
                                return objectMapper.convertValue(result.get("prices"),
                                        objectMapper.getTypeFactory().constructCollectionType(List.class, PriceListPrice.class));
                            }
                        }
                        return List.<PriceListPrice>of();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse fixed prices add response", e);
                    }
                });
    }

    public Mono<Boolean> deleteFixedPrices(String shop, String accessToken, String priceListId, List<String> variantIds) {
        String mutation = """
            mutation priceListFixedPricesDelete($priceListId: ID!, $variantIds: [ID!]!) {
                priceListFixedPricesDelete(priceListId: $priceListId, variantIds: $variantIds) {
                    deletedFixedPriceVariantIds
                    userErrors { field message }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("priceListId", priceListId);
        variables.put("variantIds", variantIds);

        return graphQLClient.query(shop, accessToken, mutation, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    return data != null && data.has("priceListFixedPricesDelete") &&
                           !data.get("priceListFixedPricesDelete").get("userErrors").elements().hasNext();
                });
    }

    public Mono<PriceListPriceConnection> getPrices(String shop, String accessToken, String priceListId, int first, String after) {
        String query = """
            query getPriceListPrices($id: ID!, $first: Int!, $after: String) {
                priceList(id: $id) {
                    prices(first: $first, after: $after) {
                        edges {
                            node {
                                price {
                                    amount
                                    currencyCode
                                }
                                compareAtPrice {
                                    amount
                                    currencyCode
                                }
                                originType
                                variant {
                                    id
                                    title
                                    sku
                                }
                            }
                            cursor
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
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", priceListId);
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    try {
                        JsonNode data = response.getData();
                        if (data != null && data.has("priceList") && !data.get("priceList").isNull()) {
                            JsonNode priceList = data.get("priceList");
                            if (priceList.has("prices")) {
                                return objectMapper.treeToValue(priceList.get("prices"), PriceListPriceConnection.class);
                            }
                        }
                        return new PriceListPriceConnection();
                    } catch (Exception e) {
                        throw new ShopifyApiException("Failed to parse price list prices response", e);
                    }
                });
    }

    private PriceList extractPriceListFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("priceList") && !data.get("priceList").isNull()) {
                return objectMapper.treeToValue(data.get("priceList"), PriceList.class);
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting price list from response", e);
            throw new ShopifyApiException("Failed to parse price list response", e);
        }
    }
}
