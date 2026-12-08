package io.github.astroryan.commerce.shopify.service.order;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.ShopifyRestClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.model.order.Order;
import io.github.astroryan.commerce.shopify.model.order.OrderCancelReason;
import io.github.astroryan.commerce.shopify.model.order.OrderConnection;
import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import io.github.astroryan.commerce.shopify.model.order.OrderDisplayFinancialStatus;
import io.github.astroryan.commerce.shopify.model.order.OrderDisplayFulfillmentStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderServiceTest {
    
    @Mock
    private ShopifyGraphQLClient graphQLClient;
    
    private ObjectMapper objectMapper;
    private OrderService orderService;
    
    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.registerModule(new JavaTimeModule());
        orderService = new OrderService(graphQLClient, objectMapper);
    }
    
    @Test
    @DisplayName("Should fetch orders successfully")
    void testGetOrders() {
        // Given
        String shop = "test-shop.myshopify.com";
        String accessToken = "test-token";
        
        GraphQLResponse mockResponse = createMockOrdersResponse();
        
        when(graphQLClient.query(eq(shop), eq(accessToken), anyString(), anyMap()))
            .thenReturn(Mono.just(mockResponse));
        
        // When
        Mono<OrderConnection> result = orderService.getOrders(shop, accessToken, 10, null, null);
        
        // Then
        StepVerifier.create(result)
            .assertNext(orders -> {
                assertThat(orders).isNotNull();
                assertThat(orders.getOrderEdges()).hasSize(2);
                assertThat(orders.getOrderEdges().get(0).getNode().getName()).isEqualTo("#1001");
                assertThat(orders.getOrderEdges().get(0).getNode().getTotalPrice()).isNotNull();
                assertThat(orders.getOrderEdges().get(0).getNode().getDisplayFinancialStatus())
                    .isEqualTo(OrderDisplayFinancialStatus.PAID);
                assertThat(orders.getOrderEdges().get(1).getNode().getName()).isEqualTo("#1002");
            })
            .verifyComplete();
    }
    
    @Test
    @DisplayName("Should get single order by ID")
    void testGetOrder() {
        // Given
        String shop = "test-shop.myshopify.com";
        String accessToken = "test-token";
        String orderId = "gid://shopify/Order/1001";
        
        GraphQLResponse mockResponse = createMockSingleOrderResponse();
        
        when(graphQLClient.query(eq(shop), eq(accessToken), anyString(), anyMap()))
            .thenReturn(Mono.just(mockResponse));
        
        // When
        Mono<Order> result = orderService.getOrder(shop, accessToken, orderId);
        
        // Then
        StepVerifier.create(result)
            .assertNext(order -> {
                assertThat(order).isNotNull();
                assertThat(order.getId().getValue()).isEqualTo("gid://shopify/Order/1001");
                assertThat(order.getName()).isEqualTo("#1001");
                assertThat(order.getNumber()).isEqualTo(1001);
                assertThat(order.getDisplayFinancialStatus()).isEqualTo(OrderDisplayFinancialStatus.PAID);
                assertThat(order.getDisplayFulfillmentStatus()).isEqualTo(OrderDisplayFulfillmentStatus.UNFULFILLED);
                assertThat(order.getTotalPriceSet().getShopMoney().getAmount()).isEqualTo("100.00");
                assertThat(order.getEmail()).isEqualTo("customer@example.com");
            })
            .verifyComplete();
    }
    
    
    
    @Test
    @DisplayName("Should cancel order successfully")
    void testCancelOrder() {
        // Given
        String shop = "test-shop.myshopify.com";
        String accessToken = "test-token";
        String orderId = "gid://shopify/Order/1001";
        String reason = "Customer requested cancellation";
        
        // orderCancel starts a job; the deprecated method then reads the order
        ArgumentCaptor<String> documents = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<Map<String, Object>> variables = ArgumentCaptor.forClass(Map.class);
        when(graphQLClient.query(eq(shop), eq(accessToken), documents.capture(), variables.capture()))
            .thenReturn(Mono.just(createMockCancelJobResponse()), Mono.just(createMockCancelledOrderResponse()));

        // When
        Mono<Order> result = orderService.cancelOrder(shop, accessToken, orderId, reason, true, true);

        // Then
        StepVerifier.create(result)
            .assertNext(order -> {
                assertThat(order).isNotNull();
                assertThat(order.getId().getValue()).isEqualTo("gid://shopify/Order/1001");
                assertThat(order.getCancelledAt()).isNotNull();
                assertThat(order.getCancelReason()).isEqualTo(OrderCancelReason.CUSTOMER);
            })
            .verifyComplete();

        // The mutation has the 2026-10 arguments: reason and restock are required, refund is a refund method
        String mutation = documents.getAllValues().get(0);
        assertThat(mutation).contains("$reason: OrderCancelReason!", "$restock: Boolean!", "refundMethod: $refundMethod", "orderCancelUserErrors");
        assertThat(mutation).doesNotContain("refund: $refund");
        Map<String, Object> cancelVariables = variables.getAllValues().get(0);
        assertThat(cancelVariables.get("reason")).isEqualTo(OrderCancelReason.OTHER);
        assertThat(cancelVariables.get("staffNote")).isEqualTo(reason);
        assertThat(cancelVariables.get("restock")).isEqualTo(false);
        assertThat(cancelVariables.get("refundMethod")).isEqualTo(Map.of("originalPaymentMethodsRefund", true));
    }

    @Test
    @DisplayName("Should return the cancel job and send the cancel reason")
    void testCancelOrderReturnsJob() {
        // Given
        String shop = "test-shop.myshopify.com";
        String accessToken = "test-token";
        ArgumentCaptor<Map<String, Object>> variables = ArgumentCaptor.forClass(Map.class);
        when(graphQLClient.query(eq(shop), eq(accessToken), anyString(), variables.capture()))
            .thenReturn(Mono.just(createMockCancelJobResponse()));

        // When
        Mono<JsonNode> result = orderService.cancelOrder(shop, accessToken, "gid://shopify/Order/1001",
            OrderCancelReason.CUSTOMER, true, null, null, null);

        // Then
        StepVerifier.create(result)
            .assertNext(job -> {
                assertThat(job.get("id").asText()).isEqualTo("gid://shopify/Job/1");
                assertThat(job.get("done").asBoolean()).isFalse();
            })
            .verifyComplete();
        assertThat(variables.getValue())
            .containsEntry("reason", OrderCancelReason.CUSTOMER)
            .containsEntry("restock", true)
            .doesNotContainKeys("refundMethod", "notifyCustomer", "staffNote");
    }
    
    @Test
    @DisplayName("Should handle GraphQL errors gracefully")
    void testHandleGraphQLErrors() {
        // Given
        String shop = "test-shop.myshopify.com";
        String accessToken = "test-token";
        
        // The GraphQL client reports top-level errors as ShopifyGraphQLException
        ShopifyGraphQLException.GraphQLError error = new ShopifyGraphQLException.GraphQLError(
            "Invalid global id 'invalid-id'", null, List.of("order"), "{code=argumentLiteralsIncompatible}");

        when(graphQLClient.query(eq(shop), eq(accessToken), anyString(), anyMap()))
            .thenReturn(Mono.error(new ShopifyGraphQLException(error.getMessage(), List.of(error))));

        // When
        Mono<Order> result = orderService.getOrder(shop, accessToken, "invalid-id");

        // Then: the service passes the client's error on
        StepVerifier.create(result)
            .expectErrorSatisfies(throwable -> assertThat(throwable)
                .isInstanceOf(ShopifyGraphQLException.class)
                .hasMessageContaining("Invalid global id"))
            .verify();
    }
    
    // Helper methods to create mock responses
    
    private GraphQLResponse createMockOrdersResponse() {
        ObjectNode data = objectMapper.createObjectNode();
        ObjectNode orders = data.putObject("orders");
        
        var edges = orders.putArray("edges");
        
        // Order 1
        var edge1 = edges.addObject();
        var node1 = edge1.putObject("node");
        node1.put("id", "gid://shopify/Order/1001");
        node1.put("name", "#1001");
        node1.put("email", "customer1@example.com");
        node1.put("number", 1001);
        node1.put("displayFinancialStatus", "PAID");
        node1.put("displayFulfillmentStatus", "FULFILLED");

        node1.put("totalPrice", "100.00");
        
        // Order 2
        var edge2 = edges.addObject();
        var node2 = edge2.putObject("node");
        node2.put("id", "gid://shopify/Order/1002");
        node2.put("name", "#1002");
        node2.put("email", "customer2@example.com");
        
        node2.put("totalPrice", "200.00");
        
        // Page info
        var pageInfo = orders.putObject("pageInfo");
        pageInfo.put("hasNextPage", false);
        pageInfo.put("hasPreviousPage", false);
        
        GraphQLResponse response = new GraphQLResponse();
        response.setData(data);
        return response;
    }
    
    private GraphQLResponse createMockSingleOrderResponse() {
        ObjectNode data = objectMapper.createObjectNode();
        ObjectNode order = data.putObject("order");
        order.put("id", "gid://shopify/Order/1001");
        order.put("name", "#1001");
        order.put("email", "customer@example.com");
        order.put("number", 1001);
        order.put("displayFinancialStatus", "PAID");
        order.put("displayFulfillmentStatus", "UNFULFILLED");
        order.put("createdAt", "2026-10-01T00:00:00Z");

        // The deprecated scalar is still selected next to the money bag
        order.put("totalPrice", "100.00");
        ObjectNode totalPriceSet = order.putObject("totalPriceSet");
        totalPriceSet.putObject("shopMoney").put("amount", "100.00").put("currencyCode", "USD");
        totalPriceSet.putObject("presentmentMoney").put("amount", "100.00").put("currencyCode", "USD");
        
        GraphQLResponse response = new GraphQLResponse();
        response.setData(data);
        return response;
    }
    
    
    
    private GraphQLResponse createMockCancelJobResponse() {
        ObjectNode data = objectMapper.createObjectNode();
        ObjectNode orderCancel = data.putObject("orderCancel");

        ObjectNode job = orderCancel.putObject("job");
        job.put("id", "gid://shopify/Job/1");
        job.put("done", false);

        orderCancel.putArray("orderCancelUserErrors");

        GraphQLResponse response = new GraphQLResponse();
        response.setData(data);
        return response;
    }

    private GraphQLResponse createMockCancelledOrderResponse() {
        ObjectNode data = objectMapper.createObjectNode();
        ObjectNode order = data.putObject("order");
        order.put("id", "gid://shopify/Order/1001");
        order.put("cancelledAt", "2026-10-15T00:00:00Z");
        order.put("cancelReason", "CUSTOMER");
        order.put("displayFinancialStatus", "REFUNDED");

        GraphQLResponse response = new GraphQLResponse();
        response.setData(data);
        return response;
    }
}