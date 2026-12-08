package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.order.Order;
import io.github.astroryan.commerce.shopify.model.order.OrderCancelReason;
import io.github.astroryan.commerce.shopify.model.order.OrderDisplayFinancialStatus;
import io.github.astroryan.commerce.shopify.model.order.OrderDisplayFulfillmentStatus;
import io.github.astroryan.commerce.shopify.model.order.OrderLineItem;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Orders through {@code ShopifyApi.getOrders()} against the mock server:
 * the 2026-10 selections, the response DTO and the new orderCancel.
 */
@DisplayName("Order Integration Tests")
public class OrderIntegrationTest extends BaseIntegrationTest {

    private static final String ORDER_ID = "gid://shopify/Order/148977776";

    @Test
    @DisplayName("Should read an order in the 2026-10 shape, with new and deprecated fields")
    @SuppressWarnings("deprecation")
    void testGetOrder() throws Exception {
        enqueueFixture("admin-graphql/orders/order.json");

        StepVerifier.create(shopifyApi.getOrders().getOrder(shop, ACCESS_TOKEN, ORDER_ID))
            .assertNext(order -> {
                assertThat(order.getId().getValue()).isEqualTo(ORDER_ID);
                assertThat(order.getName()).isEqualTo("#1136");
                // The fields that replace financialStatus, fulfillmentStatus and orderNumber
                assertThat(order.getDisplayFinancialStatus()).isEqualTo(OrderDisplayFinancialStatus.PARTIALLY_REFUNDED);
                assertThat(order.getDisplayFulfillmentStatus()).isEqualTo(OrderDisplayFulfillmentStatus.IN_PROGRESS);
                assertThat(order.getNumber()).isEqualTo(136);
                assertThat(order.getFinancialStatus()).isNull();
                assertThat(order.getFulfillmentStatus()).isNull();
                assertThat(order.getOrderNumber()).isNull();

                // Money bags, with shop and presentment currency
                assertThat(order.getTotalPriceSet().getShopMoney().getAmount()).isEqualTo("37.40");
                assertThat(order.getTotalPriceSet().getShopMoney().getCurrencyCode()).isEqualTo("USD");
                assertThat(order.getTotalPriceSet().getPresentmentMoney().getAmount()).isEqualTo("51.24");
                assertThat(order.getTotalPriceSet().getPresentmentMoney().getCurrencyCode()).isEqualTo("CAD");
                assertThat(order.getCurrentSubtotalPriceSet().getShopMoney().getAmount()).isEqualTo("30.00");
                assertThat(order.getCurrentTotalTaxSet().getShopMoney().getAmount()).isEqualTo("2.40");
                assertThat(order.getCurrentTotalPriceSet().getPresentmentMoney().getCurrencyCode()).isEqualTo("CAD");
                assertThat(order.getTotalShippingPriceSet().getShopMoney().getAmount()).isEqualTo("5.00");
                // The deprecated scalars are still selected and filled
                assertThat(order.getTotalPrice().toBigDecimal()).isEqualByComparingTo("37.40");
                assertThat(order.getSubtotalPrice().toBigDecimal()).isEqualByComparingTo("30.00");

                assertThat(order.getShippingAddress().getCountryCode()).isEqualTo("CA");
                assertThat(order.getBillingAddress().getCity()).isEqualTo("Ottawa");
                assertThat(order.getCreatedAt()).isNotNull();

                assertThat(order.getLineItems().getOrderLineItemEdges()).hasSize(2);
                OrderLineItem lineItem = order.getLineItems().getOrderLineItemEdges().get(0).getNode();
                assertThat(lineItem.getId().getValue()).isEqualTo("gid://shopify/LineItem/510711879");
                assertThat(lineItem.getQuantity()).isEqualTo(2);
                assertThat(lineItem.getIsGiftCard()).isFalse();
                assertThat(lineItem.getGiftCard()).isNull();
                assertThat(lineItem.getOriginalUnitPrice().toBigDecimal()).isEqualByComparingTo("15.00");
                assertThat(lineItem.getCustomAttributes().get(0).getKey()).isEqualTo("engraving");
                assertThat(order.getLineItems().getOrderLineItemEdges().get(1).getNode().getIsGiftCard()).isTrue();
                assertThat(order.getLineItems().getPageInfo().getHasNextPage()).isFalse();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        String query = query(body);
        assertThat(query).contains("displayFinancialStatus", "displayFulfillmentStatus", " number ", "isGiftCard",
            "totalPriceSet { shopMoney { amount currencyCode } presentmentMoney { amount currencyCode } }",
            "currentSubtotalPriceSet {", "currentTotalTaxSet {");
        // Fields that are not on Order or LineItem in 2026-10
        assertThat(query).doesNotContain(" financialStatus", " fulfillmentStatus displayFulfillmentStatus", "orderNumber",
            "currentSubtotalPrice ", "currentTotalTax ", " giftCard", "originalTotalPrice", "discountedTotalPrice");
        assertThat(body.path("variables").path("id").asText()).isEqualTo(ORDER_ID);
    }

    @Test
    @DisplayName("Should list orders with display statuses and enum values added for 2026-10")
    void testGetOrders() throws Exception {
        enqueueFixture("admin-graphql/orders/orders.json");

        StepVerifier.create(shopifyApi.getOrders().getOrders(shop, ACCESS_TOKEN, 2, null, "created_at:>=2026-11-01"))
            .assertNext(orders -> {
                assertThat(orders.getOrderEdges()).hasSize(2);
                Order paid = orders.getOrderEdges().get(0).getNode();
                assertThat(paid.getDisplayFinancialStatus()).isEqualTo(OrderDisplayFinancialStatus.PAID);
                assertThat(paid.getDisplayFulfillmentStatus()).isEqualTo(OrderDisplayFulfillmentStatus.UNFULFILLED);
                assertThat(paid.getNumber()).isEqualTo(136);

                Order declined = orders.getOrderEdges().get(1).getNode();
                assertThat(declined.getCancelReason()).isEqualTo(OrderCancelReason.DECLINED);
                assertThat(declined.getDisplayFinancialStatus()).isEqualTo(OrderDisplayFinancialStatus.VOIDED);
                assertThat(declined.getDisplayFulfillmentStatus()).isEqualTo(OrderDisplayFulfillmentStatus.REQUEST_DECLINED);
                assertThat(declined.getTest()).isTrue();
                assertThat(orders.getOrderEdges().get(1).getCursor()).isEqualTo("eyJsYXN0X2lkIjoxMTY3NTc2NTF9");
                assertThat(orders.getPageInfo().getEndCursor()).isEqualTo("eyJsYXN0X2lkIjoxMTY3NTc2NTF9");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("orders(first: $first, after: $after, query: $query)", "displayFinancialStatus", " number ");
        assertThat(query(body)).doesNotContain(" financialStatus", "orderNumber");
        assertThat(body.path("variables").path("query").asText()).isEqualTo("created_at:>=2026-11-01");
    }

    @Test
    @DisplayName("Should cancel an order with reason, restock and refundMethod, and return the job")
    void testCancelOrder() throws Exception {
        enqueueFixture("admin-graphql/orders/order-cancel.json");

        StepVerifier.create(shopifyApi.getOrders().cancelOrder(shop, ACCESS_TOKEN, ORDER_ID,
                OrderCancelReason.STAFF, true, false, true, "Duplicate order"))
            .assertNext(job -> {
                assertThat(job.path("id").asText()).startsWith("gid://shopify/Job/");
                assertThat(job.path("done").asBoolean()).isFalse();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "$reason: OrderCancelReason!", "$restock: Boolean!", "$refundMethod: OrderCancelRefundMethodInput",
            "orderCancel(orderId: $orderId, reason: $reason, restock: $restock, notifyCustomer: $notifyCustomer, refundMethod: $refundMethod, staffNote: $staffNote)",
            "job { id done }", "orderCancelUserErrors { field message code }");
        // orderCancel has no refund argument and its payload has no order
        assertThat(query(body)).doesNotContain("refund: $refund", "order {");

        JsonNode variables = body.path("variables");
        assertThat(variables.path("orderId").asText()).isEqualTo(ORDER_ID);
        assertThat(variables.path("reason").asText()).isEqualTo("STAFF");
        assertThat(variables.path("restock").asBoolean()).isTrue();
        assertThat(variables.path("notifyCustomer").asBoolean(true)).isFalse();
        assertThat(variables.path("refundMethod").path("originalPaymentMethodsRefund").asBoolean()).isTrue();
        assertThat(variables.path("staffNote").asText()).isEqualTo("Duplicate order");
    }

    @Test
    @DisplayName("Should report orderCancelUserErrors as ShopifyApiException")
    void testCancelOrderUserErrors() {
        enqueueFixture("admin-graphql/orders/order-cancel-user-errors.json");

        StepVerifier.create(shopifyApi.getOrders().cancelOrder(shop, ACCESS_TOKEN, ORDER_ID,
                OrderCancelReason.CUSTOMER, false, null, null, null))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("Cannot cancel a fulfilled order"))
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Deprecated cancelOrder should cancel without restock, then read the order")
    @SuppressWarnings("deprecation")
    void testDeprecatedCancelOrder() throws Exception {
        enqueueFixture("admin-graphql/orders/order-cancel.json");
        enqueueFixture("admin-graphql/orders/order-cancelled.json");

        StepVerifier.create(shopifyApi.getOrders().cancelOrder(shop, ACCESS_TOKEN, ORDER_ID, "Customer changed their mind", true, false))
            .assertNext(order -> {
                assertThat(order.getId().getValue()).isEqualTo(ORDER_ID);
                assertThat(order.getCancelReason()).isEqualTo(OrderCancelReason.STAFF);
                assertThat(order.getCancelledAt()).isNotNull();
                assertThat(order.getDisplayFinancialStatus()).isEqualTo(OrderDisplayFinancialStatus.REFUNDED);
            })
            .expectComplete()
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        JsonNode cancel = takeAdminGraphQLRequest();
        assertThat(query(cancel)).startsWith("mutation orderCancel(");
        // A reason that is not an OrderCancelReason value is sent as OTHER with the text as staff note
        assertThat(cancel.path("variables").path("reason").asText()).isEqualTo("OTHER");
        assertThat(cancel.path("variables").path("staffNote").asText()).isEqualTo("Customer changed their mind");
        assertThat(cancel.path("variables").path("restock").asBoolean(true)).isFalse();
        assertThat(cancel.path("variables").path("notifyCustomer").asBoolean()).isTrue();
        assertThat(cancel.path("variables").path("refundMethod").path("originalPaymentMethodsRefund").asBoolean(true)).isFalse();

        JsonNode read = takeAdminGraphQLRequest();
        assertThat(query(read)).startsWith("query getCancelledOrder(").contains("order(id: $id)", "cancelledAt");
        assertThat(read.path("variables").path("id").asText()).isEqualTo(ORDER_ID);
    }
}
