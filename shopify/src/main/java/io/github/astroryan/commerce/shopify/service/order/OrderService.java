package io.github.astroryan.commerce.shopify.service.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.order.Order;
import io.github.astroryan.commerce.shopify.model.order.OrderCancelReason;
import io.github.astroryan.commerce.shopify.model.order.OrderConnection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;

/**
 * Service for managing Shopify orders.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderService {
    
    private final ShopifyGraphQLClient graphQLClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;
    
    /**
     * Retrieves a single order by ID.
     *
     * @param shop the shop domain
     * @param accessToken the access token
     * @param orderId the order ID
     * @return Mono of Order
     */
    public Mono<Order> getOrder(String shop, String accessToken, String orderId) {
        String query = """
            query getOrder($id: ID!) {
                order(id: $id) {
                    id
                    cancelReason
                    cancelledAt
                    confirmed
                    createdAt
                    currencyCode
                    currentSubtotalPriceSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                    currentTotalTaxSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                    currentTotalPriceSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                    email
                    displayFinancialStatus
                    displayFulfillmentStatus
                    name
                    number
                    phone
                    processedAt
                    billingAddress {
                        id
                        address1
                        address2
                        city
                        company
                        country
                        countryCode
                        firstName
                        lastName
                        phone
                        province
                        provinceCode
                        zip
                    }
                    shippingAddress {
                        id
                        address1
                        address2
                        city
                        company
                        country
                        countryCode
                        firstName
                        lastName
                        phone
                        province
                        provinceCode
                        zip
                    }
                    updatedAt
                    test
                    lineItems(first: 250) {
                        edges {
                            node {
                                id
                                quantity
                                title
                                variantTitle
                                name
                                sku
                                vendor
                                requiresShipping
                                taxable
                                isGiftCard
                                fulfillmentStatus
                                fulfillableQuantity
                                refundableQuantity
                                originalUnitPrice
                                discountedUnitPrice
                                totalDiscount
                                customAttributes {
                                    key
                                    value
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
                    canMarkAsPaid
                    canNotifyCustomer
                    totalPrice
                    subtotalPrice
                    totalShippingPrice
                    totalTax
                    totalPriceSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                    subtotalPriceSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                    totalShippingPriceSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                    totalTaxSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }
                }
            }
            """;
        
        Map<String, Object> variables = new HashMap<>();
        variables.put("id", orderId);
        
        return graphQLClient.query(shop, accessToken, query, variables)
            .map(this::extractOrderFromResponse);
    }
    
    /**
     * Retrieves a list of orders with pagination.
     *
     * @param shop the shop domain
     * @param accessToken the access token
     * @param first the number of orders to retrieve
     * @param after the cursor for pagination
     * @param query the search query (optional)
     * @return Mono of OrderConnection
     */
    public Mono<OrderConnection> getOrders(String shop, String accessToken, Integer first, String after, String query) {
        String graphQLQuery = """
            query getOrders($first: Int!, $after: String, $query: String) {
                orders(first: $first, after: $after, query: $query) {
                    edges {
                        node {
                            id
                            cancelReason
                            cancelledAt
                            confirmed
                            createdAt
                            currencyCode
                            email
                            displayFinancialStatus
                            displayFulfillmentStatus
                            name
                            number
                            phone
                            processedAt
                            updatedAt
                            test
                            totalPrice
                            subtotalPrice
                            totalShippingPrice
                            totalTax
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
        variables.put("first", first != null ? first : 10);
        if (after != null) {
            variables.put("after", after);
        }
        if (query != null) {
            variables.put("query", query);
        }
        
        return graphQLClient.query(shop, accessToken, graphQLQuery, variables)
            .map(this::extractOrderConnectionFromResponse);
    }
    
    /**
     * Marks an order as paid.
     *
     * @param shop the shop domain
     * @param accessToken the access token
     * @param orderId the order ID
     * @return Mono of Order
     */
    public Mono<Order> markOrderAsPaid(String shop, String accessToken, String orderId) {
        String mutation = """
            mutation orderMarkAsPaid($input: OrderMarkAsPaidInput!) {
                orderMarkAsPaid(input: $input) {
                    order {
                        id
                        displayFinancialStatus
                        updatedAt
                    }
                    userErrors {
                        field
                        message
                    }
                }
            }
            """;
        
        Map<String, Object> input = new HashMap<>();
        input.put("id", orderId);
        
        Map<String, Object> variables = new HashMap<>();
        variables.put("input", input);
        
        return graphQLClient.query(shop, accessToken, mutation, variables)
            .map(this::extractOrderFromMutationResponse);
    }
    
    /**
     * Cancels an order. Shopify cancels the order in a background job; the returned job
     * can be polled until {@code done} is true.
     *
     * @param shop the shop domain
     * @param accessToken the access token
     * @param orderId the order ID
     * @param reason the cancellation reason
     * @param restock whether to restock the inventory committed to the order
     * @param notifyCustomer whether to notify the customer (optional)
     * @param refund whether to refund the order to the original payment methods (optional)
     * @param staffNote a staff-facing note about the cancellation (optional)
     * @return Mono of the job node ({@code id}, {@code done})
     */
    public Mono<JsonNode> cancelOrder(String shop, String accessToken, String orderId, OrderCancelReason reason,
                                      boolean restock, Boolean notifyCustomer, Boolean refund, String staffNote) {
        String mutation = """
            mutation orderCancel($orderId: ID!, $reason: OrderCancelReason!, $restock: Boolean!, $notifyCustomer: Boolean, $refundMethod: OrderCancelRefundMethodInput, $staffNote: String) {
                orderCancel(orderId: $orderId, reason: $reason, restock: $restock, notifyCustomer: $notifyCustomer, refundMethod: $refundMethod, staffNote: $staffNote) {
                    job {
                        id
                        done
                    }
                    orderCancelUserErrors {
                        field
                        message
                        code
                    }
                }
            }
            """;

        Map<String, Object> variables = new HashMap<>();
        variables.put("orderId", orderId);
        variables.put("reason", reason);
        variables.put("restock", restock);
        if (notifyCustomer != null) {
            variables.put("notifyCustomer", notifyCustomer);
        }
        if (refund != null) {
            variables.put("refundMethod", Map.of("originalPaymentMethodsRefund", refund));
        }
        if (staffNote != null) {
            variables.put("staffNote", staffNote);
        }

        return graphQLClient.query(shop, accessToken, mutation, variables)
            .map(this::extractJobFromCancelResponse);
    }

    /**
     * Cancels an order.
     *
     * @param shop the shop domain
     * @param accessToken the access token
     * @param orderId the order ID
     * @param reason the cancellation reason (an OrderCancelReason value; other text is sent as staff note with reason OTHER)
     * @param notifyCustomer whether to notify the customer
     * @param refund whether to refund the order
     * @return Mono of Order, read after the cancel job was started; it may not show the cancellation yet
     * @deprecated orderCancel now requires {@code reason} and {@code restock} and returns a job, not the order.
     *             Use {@link #cancelOrder(String, String, String, OrderCancelReason, boolean, Boolean, Boolean, String)}.
     *             This method does not restock.
     */
    @Deprecated
    public Mono<Order> cancelOrder(String shop, String accessToken, String orderId, String reason, Boolean notifyCustomer, Boolean refund) {
        String query = """
            query getCancelledOrder($id: ID!) {
                order(id: $id) {
                    id
                    cancelReason
                    cancelledAt
                    displayFinancialStatus
                    displayFulfillmentStatus
                    updatedAt
                }
            }
            """;

        // A reason that is not an OrderCancelReason value is sent as OTHER with the text as staff note
        OrderCancelReason cancelReason = OrderCancelReason.OTHER;
        String staffNote = null;
        if (reason != null) {
            try {
                cancelReason = OrderCancelReason.valueOf(reason.trim().toUpperCase());
            } catch (IllegalArgumentException e) {
                staffNote = reason.length() > 255 ? reason.substring(0, 255) : reason;
            }
        }

        Map<String, Object> variables = new HashMap<>();
        variables.put("id", orderId);

        return cancelOrder(shop, accessToken, orderId, cancelReason, false, notifyCustomer, refund, staffNote)
            .flatMap(job -> graphQLClient.query(shop, accessToken, query, variables))
            .map(this::extractOrderFromResponse);
    }
    
    private Order extractOrderFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("order")) {
                JsonNode orderNode = data.get("order");
                if (!orderNode.isNull()) {
                    return objectMapper.treeToValue(orderNode, Order.class);
                }
            }
            return null;
        } catch (Exception e) {
            log.error("Error extracting order from response", e);
            throw new ShopifyApiException("Failed to parse order response", e);
        }
    }
    
    private OrderConnection extractOrderConnectionFromResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("orders")) {
                JsonNode ordersNode = data.get("orders");
                return objectMapper.treeToValue(ordersNode, OrderConnection.class);
            }
            return new OrderConnection();
        } catch (Exception e) {
            log.error("Error extracting order connection from response", e);
            throw new ShopifyApiException("Failed to parse orders response", e);
        }
    }
    
    private Order extractOrderFromMutationResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("orderMarkAsPaid")) {
                JsonNode mutationNode = data.get("orderMarkAsPaid");
                
                // Check for user errors first
                if (mutationNode.has("userErrors")) {
                    JsonNode userErrors = mutationNode.get("userErrors");
                    if (userErrors.isArray() && userErrors.size() > 0) {
                        StringBuilder errorMessage = new StringBuilder("Order mutation failed: ");
                        for (JsonNode error : userErrors) {
                            String field = error.has("field") ? error.get("field").asText() : "unknown";
                            String message = error.has("message") ? error.get("message").asText() : "unknown error";
                            errorMessage.append(String.format("[%s: %s] ", field, message));
                        }
                        throw new ShopifyApiException(errorMessage.toString());
                    }
                }
                
                // Extract the order
                if (mutationNode.has("order")) {
                    JsonNode orderNode = mutationNode.get("order");
                    if (!orderNode.isNull()) {
                        return objectMapper.treeToValue(orderNode, Order.class);
                    }
                }
            }
            return null;
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting order from mutation response", e);
            throw new ShopifyApiException("Failed to parse order mutation response", e);
        }
    }
    
    private JsonNode extractJobFromCancelResponse(GraphQLResponse response) {
        try {
            JsonNode data = response.getData();
            if (data != null && data.has("orderCancel")) {
                JsonNode mutationNode = data.get("orderCancel");

                // Check for user errors first
                if (mutationNode.has("orderCancelUserErrors")) {
                    JsonNode userErrors = mutationNode.get("orderCancelUserErrors");
                    if (userErrors.isArray() && userErrors.size() > 0) {
                        StringBuilder errorMessage = new StringBuilder("Order cancellation failed: ");
                        for (JsonNode error : userErrors) {
                            String field = error.has("field") ? error.get("field").asText() : "unknown";
                            String message = error.has("message") ? error.get("message").asText() : "unknown error";
                            errorMessage.append(String.format("[%s: %s] ", field, message));
                        }
                        throw new ShopifyApiException(errorMessage.toString());
                    }
                }
                
                // Extract the job
                if (mutationNode.has("job")) {
                    return mutationNode.get("job");
                }
            }
            return objectMapper.nullNode();
        } catch (ShopifyApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Error extracting job from cancel response", e);
            throw new ShopifyApiException("Failed to parse order cancel response", e);
        }
    }
}