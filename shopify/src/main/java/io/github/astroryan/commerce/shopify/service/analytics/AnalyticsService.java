package io.github.astroryan.commerce.shopify.service.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.model.analytics.ShopifyqlResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for Shopify Analytics API operations.
 * Provides access to ShopifyQL queries for analytics and reporting.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;

    /**
     * Execute a ShopifyQL query.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param query ShopifyQL query string
     * @return ShopifyQL response with table data
     */
    public Mono<ShopifyqlResponse> executeShopifyqlQuery(String shop, String accessToken, String query) {
        String graphqlQuery = """
            query shopifyqlQuery($query: String!) {
                shopifyqlQuery(query: $query) {
                    tableData {
                        columns {
                            name
                            dataType
                            displayName
                        }
                        rows
                    }
                    parseErrors
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("query", query);

        return graphQLClient.query(shop, accessToken, graphqlQuery, variables)
                .map(response -> {
                    JsonNode data = response.getData();
                    if (data != null && data.has("shopifyqlQuery") && !data.get("shopifyqlQuery").isNull()) {
                        return objectMapper.convertValue(toResponseShape(data.get("shopifyqlQuery")), ShopifyqlResponse.class);
                    }
                    return null;
                });
    }

    // ShopifyqlQueryResponse returns parse errors as strings and rows as JSON; the DTO holds
    // error objects and one list of values per row, in column order
    private JsonNode toResponseShape(JsonNode queryResponse) {
        ObjectNode result = objectMapper.createObjectNode();

        ArrayNode parseErrors = result.putArray("parseErrors");
        for (JsonNode parseError : queryResponse.path("parseErrors")) {
            parseErrors.addObject().put("message", parseError.asText());
        }

        JsonNode tableData = queryResponse.path("tableData");
        if (tableData.isObject()) {
            ObjectNode table = result.putObject("tableData");
            table.set("columns", tableData.path("columns"));
            ArrayNode unformattedData = table.putArray("unformattedData");
            ArrayNode rowData = table.putArray("rowData");
            for (JsonNode row : tableData.path("rows")) {
                ArrayNode values = unformattedData.addArray();
                ArrayNode texts = rowData.addArray();
                if (row.isObject()) {
                    for (JsonNode column : tableData.path("columns")) {
                        values.add(row.get(column.path("name").asText()));
                    }
                } else if (row.isArray()) {
                    values.addAll((ArrayNode) row);
                }
                for (JsonNode value : values) {
                    texts.add(value.isNull() ? null : value.asText());
                }
            }
        }
        return result;
    }

    /**
     * Get sales report data.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param fromDate Start date (YYYY-MM-DD)
     * @param toDate End date (YYYY-MM-DD)
     * @return Sales data response
     */
    public Mono<ShopifyqlResponse> getSalesReport(String shop, String accessToken, String fromDate, String toDate) {
        String query = String.format(
            "FROM sales SINCE %s UNTIL %s SHOW total_sales, order_count BY day ORDER BY day",
            fromDate, toDate
        );
        return executeShopifyqlQuery(shop, accessToken, query);
    }

    /**
     * Get orders report data.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param fromDate Start date (YYYY-MM-DD)
     * @param toDate End date (YYYY-MM-DD)
     * @return Orders data response
     */
    public Mono<ShopifyqlResponse> getOrdersReport(String shop, String accessToken, String fromDate, String toDate) {
        String query = String.format(
            "FROM orders SINCE %s UNTIL %s SHOW order_count, average_order_value BY day ORDER BY day",
            fromDate, toDate
        );
        return executeShopifyqlQuery(shop, accessToken, query);
    }

    /**
     * Get product performance report.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param fromDate Start date (YYYY-MM-DD)
     * @param toDate End date (YYYY-MM-DD)
     * @param limit Number of products to return
     * @return Product performance data
     */
    public Mono<ShopifyqlResponse> getProductPerformance(String shop, String accessToken,
                                                          String fromDate, String toDate, int limit) {
        String query = String.format(
            "FROM products SINCE %s UNTIL %s SHOW product_title, total_sales, units_sold ORDER BY total_sales DESC LIMIT %d",
            fromDate, toDate, limit
        );
        return executeShopifyqlQuery(shop, accessToken, query);
    }

    /**
     * Get customer acquisition report.
     *
     * @param shop Shop domain
     * @param accessToken Access token
     * @param fromDate Start date (YYYY-MM-DD)
     * @param toDate End date (YYYY-MM-DD)
     * @return Customer acquisition data
     */
    public Mono<ShopifyqlResponse> getCustomerAcquisition(String shop, String accessToken,
                                                           String fromDate, String toDate) {
        String query = String.format(
            "FROM customers SINCE %s UNTIL %s SHOW new_customers, returning_customers BY day ORDER BY day",
            fromDate, toDate
        );
        return executeShopifyqlQuery(shop, accessToken, query);
    }
}
