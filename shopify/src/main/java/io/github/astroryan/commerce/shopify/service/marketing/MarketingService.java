package io.github.astroryan.commerce.shopify.service.marketing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.model.marketing.MarketingActivity;
import io.github.astroryan.commerce.shopify.model.marketing.MarketingActivityConnection;
import io.github.astroryan.commerce.shopify.model.marketing.MarketingActivityEdge;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Service for Shopify Marketing API operations.
 * Manages marketing activities and campaigns.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarketingService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    private static final String MARKETING_ACTIVITY_FIELDS = """
            id
            title
            activityListUrl
            adSpend {
                amount
                currencyCode
            }
            app {
                id
                title
            }
            budget {
                budgetType
                total {
                    amount
                    currencyCode
                }
            }
            createdAt
            formData
            marketingChannelType
            sourceAndMedium
            status
            statusBadgeType
            statusBadgeTypeV2
            statusLabel
            statusTransitionedAt
            tactic
            targetStatus
            updatedAt
            urlParameterValue
            utmParameters {
                campaign
                content
                medium
                source
                term
            }
            """;

    /**
     * Get a marketing activity by ID.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param activityId Marketing activity ID
     * @return Marketing activity
     */
    public Mono<MarketingActivity> getMarketingActivity(String shop, String accessToken, String activityId) {
        String query = """
            query getMarketingActivity($id: ID!) {
                marketingActivity(id: $id) {
                    %s
                }
            }
            """.formatted(MARKETING_ACTIVITY_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", activityId);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("marketingActivity")) {
                        return objectMapper.convertValue(data.get("marketingActivity"), MarketingActivity.class);
                    }
                    return null;
                });
    }

    /**
     * List marketing activities.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param first Number of items to fetch
     * @param after Cursor for pagination
     * @return Marketing activity connection
     */
    public Mono<MarketingActivityConnection> listMarketingActivities(String shop, String accessToken,
                                                                      int first, String after) {
        String query = """
            query listMarketingActivities($first: Int!, $after: String) {
                marketingActivities(first: $first, after: $after) {
                    edges {
                        cursor
                        node {
                            %s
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
            """.formatted(MARKETING_ACTIVITY_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("marketingActivities")) {
                        return mapToMarketingActivityConnection(data.get("marketingActivities"));
                    }
                    return null;
                });
    }

    /**
     * List marketing activities by status.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param status Marketing activity status
     * @param first Number of items to fetch
     * @return Marketing activity connection
     */
    public Mono<MarketingActivityConnection> listMarketingActivitiesByStatus(String shop, String accessToken,
                                                                              String status, int first) {
        String query = """
            query listMarketingActivitiesByStatus($first: Int!, $query: String) {
                marketingActivities(first: $first, query: $query) {
                    edges {
                        cursor
                        node {
                            %s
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
            """.formatted(MARKETING_ACTIVITY_FIELDS);

        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first);
        variables.put("query", "status:" + status);

        return graphQLClient.query(shop, accessToken, query, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("marketingActivities")) {
                        return mapToMarketingActivityConnection(data.get("marketingActivities"));
                    }
                    return null;
                });
    }

    private MarketingActivityConnection mapToMarketingActivityConnection(JsonNode connectionNode) {
        Map<String, Object> connection = objectMapper.convertValue(connectionNode, Map.class);

        List<Map<String, Object>> edgeList = objectMapper.convertValue(
            connection.get("edges"),
            objectMapper.getTypeFactory().constructCollectionType(List.class, Map.class));

        List<MarketingActivityEdge> edges = edgeList.stream()
                .map(edge -> {
                    MarketingActivityEdge activityEdge = new MarketingActivityEdge();
                    activityEdge.setCursor((String) edge.get("cursor"));
                    activityEdge.setNode(objectMapper.convertValue(
                        edge.get("node"), MarketingActivity.class));
                    return activityEdge;
                })
                .toList();

        PageInfo pageInfo = objectMapper.convertValue(
            connection.get("pageInfo"), PageInfo.class);

        MarketingActivityConnection result = new MarketingActivityConnection();
        result.setMarketingActivityEdges(edges);
        result.setPageInfo(pageInfo);
        return result;
    }
}
