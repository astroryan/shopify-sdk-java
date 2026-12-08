package io.github.astroryan.commerce.shopify.integration;

import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.ShopifyRestClient;
import io.github.astroryan.commerce.shopify.client.graphql.GraphQLResponse;
import io.github.astroryan.commerce.shopify.exception.ShopifyGraphQLException;
import io.github.astroryan.commerce.shopify.model.order.Order;
import io.github.astroryan.commerce.shopify.model.product.Product;
import io.github.astroryan.commerce.shopify.service.product.ProductService;
import io.github.astroryan.commerce.shopify.service.rest.RestOrderService;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;

/**
 * Integration tests using mocked Shopify clients.
 * This approach avoids the complexity of MockWebServer while still testing the service layer.
 */
@SpringBootTest
@TestPropertySource(properties = {
    "shopify.api-key=test-api-key",
    "shopify.api-secret-key=test-api-secret",
    "shopify.scopes=read_products,write_products,read_orders,write_orders",
    "shopify.api-version=2026-10",
    "shopify.admin-api-access-token=test-access-token",
    "shopify.host-name=test-shop.myshopify.com",
    "spring.profiles.active=test"
})
@Tag("integration")
@DisplayName("Shopify API Mock Integration Tests")
public class ShopifyApiMockIntegrationTest {

    @MockitoBean
    private ShopifyGraphQLClient graphQLClient;

    @MockitoBean
    private ShopifyRestClient restClient;

    @Autowired
    private ProductService productService;

    @Autowired
    private RestOrderService orderService;

    @Autowired
    private ObjectMapper objectMapper;

    private static final String TEST_SHOP = "test-shop.myshopify.com";
    private static final String TEST_ACCESS_TOKEN = "test-access-token";

    @Test
    @DisplayName("Should successfully fetch products via GraphQL")
    void testGraphQLProductQuery() {
        // Given
        GraphQLResponse mockResponse = new GraphQLResponse();
        ObjectNode dataNode = objectMapper.createObjectNode();
        ObjectNode productsNode = objectMapper.createObjectNode();
        ArrayNode edgesNode = objectMapper.createArrayNode();
        ObjectNode edgeNode = edgesNode.addObject()
            .put("cursor", "cursor1");
        edgeNode.putObject("node")
            .put("id", "gid://shopify/Product/123")
            .put("title", "Test Product")
            .put("handle", "test-product")
            .put("vendor", "Test Vendor")
            .put("status", "ACTIVE")
            .put("totalVariants", 2)
            .putObject("variantsCount")
            .put("count", 2)
            .put("precision", "EXACT");

        productsNode.set("edges", edgesNode);
        productsNode.putObject("pageInfo")
            .put("hasNextPage", false)
            .put("hasPreviousPage", false);
        dataNode.set("products", productsNode);
        mockResponse.setData(dataNode);

        when(graphQLClient.query(eq(TEST_SHOP), eq(TEST_ACCESS_TOKEN), anyString(), any()))
            .thenReturn(Mono.just(mockResponse));

        // When & Then
        StepVerifier.create(productService.getProducts(TEST_SHOP, TEST_ACCESS_TOKEN, 10, null, null))
            .assertNext(productConnection -> {
                assertThat(productConnection).isNotNull();
                assertThat(productConnection.getEdges()).hasSize(1);
                assertThat(productConnection.getEdges().get(0).getCursor()).isEqualTo("cursor1");

                Product product = productConnection.getEdges().get(0).getNode();
                assertThat(product.getId().getValue()).isEqualTo("gid://shopify/Product/123");
                assertThat(product.getTitle()).isEqualTo("Test Product");
                assertThat(product.getHandle()).isEqualTo("test-product");
                assertThat(product.getVendor()).isEqualTo("Test Vendor");
                assertThat(product.getVariantsCount().getCount()).isEqualTo(2);
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("Should successfully fetch orders via REST API")
    @SuppressWarnings("deprecation")
    void testRestOrderQuery() {
        // Given - an order in the shape of the REST Admin API 2026-10 Order resource
        ObjectNode orderNode = objectMapper.createObjectNode();
        orderNode.put("id", 12345L);
        orderNode.put("name", "#1001");
        orderNode.put("number", 1);
        orderNode.put("order_number", 1001);
        orderNode.put("email", "test@example.com");
        orderNode.put("phone", "+16135550135");
        orderNode.put("confirmed", true);
        orderNode.put("test", false);
        orderNode.put("total_price", "100.00");
        orderNode.put("currency", "USD");
        orderNode.put("financial_status", "paid");
        orderNode.put("created_at", "2026-10-01T12:00:00-04:00");

        ObjectNode ordersNode = objectMapper.createObjectNode();
        ordersNode.set("orders", objectMapper.createArrayNode().add(orderNode));

        when(restClient.getOrders(eq(TEST_SHOP), eq(TEST_ACCESS_TOKEN), isNull(), isNull(), isNull()))
            .thenReturn(Mono.just(ordersNode));

        // When & Then
        StepVerifier.create(orderService.getOrders(TEST_SHOP, TEST_ACCESS_TOKEN, null, null, null))
            .assertNext(orders -> {
                assertThat(orders).hasSize(1);

                // The fields that RestOrderService fills: those whose REST and GraphQL names are equal
                Order order = orders.get(0);
                assertThat(order.getId().getValue()).isEqualTo("12345");
                assertThat(order.getName()).isEqualTo("#1001");
                assertThat(order.getNumber()).isEqualTo(1);
                assertThat(order.getEmail()).isEqualTo("test@example.com");
                assertThat(order.getPhone()).isEqualTo("+16135550135");
                assertThat(order.getConfirmed()).isTrue();
                assertThat(order.getTest()).isFalse();

                // KNOWN LIMITATION, documented here on purpose: the response above carries order_number,
                // total_price, financial_status and created_at, and RestOrderService drops them, because it
                // maps REST JSON to the GraphQL-shaped Order. The owner decided to deprecate the service
                // instead of remapping it (claudedocs/03-integration-tests.md, D-open-2). These assertions
                // must be changed, not deleted, if the service ever maps REST orders completely.
                assertThat(order.getOrderNumber()).isNull();
                assertThat(order.getTotalPrice()).isNull();
                assertThat(order.getTotalPriceSet()).isNull();
                assertThat(order.getFinancialStatus()).isNull();
                assertThat(order.getDisplayFinancialStatus()).isNull();
                assertThat(order.getCreatedAt()).isNull();
            })
            .verifyComplete();
    }

    @Test
    @DisplayName("Should handle GraphQL errors gracefully")
    void testGraphQLErrorHandling() {
        // Given - the GraphQL client reports top-level errors as ShopifyGraphQLException
        ShopifyGraphQLException.GraphQLError error = new ShopifyGraphQLException.GraphQLError(
            "Field 'invalidField' doesn't exist on type 'Product'", null, null, "{code=undefinedField}");

        when(graphQLClient.query(eq(TEST_SHOP), eq(TEST_ACCESS_TOKEN), anyString(), any()))
            .thenReturn(Mono.error(new ShopifyGraphQLException(error.getMessage(), List.of(error))));

        // When & Then - the service passes the error on unchanged
        StepVerifier.create(productService.getProducts(TEST_SHOP, TEST_ACCESS_TOKEN, 10, null, null))
            .expectErrorSatisfies(throwable -> {
                assertThat(throwable).isInstanceOf(ShopifyGraphQLException.class)
                    .hasMessageContaining("invalidField");
                assertThat(((ShopifyGraphQLException) throwable).getErrors().get(0).getExtensions())
                    .contains("undefinedField");
            })
            .verify();
    }

    @Test
    @DisplayName("Should successfully handle empty product list")
    void testEmptyProductList() {
        // Given
        GraphQLResponse mockResponse = new GraphQLResponse();
        ObjectNode dataNode = objectMapper.createObjectNode();
        ObjectNode productsNode = objectMapper.createObjectNode();
        productsNode.set("edges", objectMapper.createArrayNode());
        productsNode.putObject("pageInfo")
            .put("hasNextPage", false)
            .put("hasPreviousPage", false);
        dataNode.set("products", productsNode);
        mockResponse.setData(dataNode);

        when(graphQLClient.query(eq(TEST_SHOP), eq(TEST_ACCESS_TOKEN), anyString(), any()))
            .thenReturn(Mono.just(mockResponse));

        // When & Then
        StepVerifier.create(productService.getProducts(TEST_SHOP, TEST_ACCESS_TOKEN, 10, null, null))
            .assertNext(productConnection -> {
                assertThat(productConnection).isNotNull();
                assertThat(productConnection.getEdges()).isEmpty();
                assertThat(productConnection.getPageInfo().getHasNextPage()).isFalse();
            })
            .verifyComplete();
    }
}
