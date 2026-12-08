package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.fulfillment.FulfillmentOrder;
import io.github.astroryan.commerce.shopify.model.fulfillment.FulfillmentStatus;
import io.github.astroryan.commerce.shopify.service.fulfillment.FulfillmentService;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Fulfillment orders and fulfillments through {@code ShopifyApi.getFulfillmentGraphQL()} and the
 * REST {@code ShopifyApi.getFulfillment()} against the mock server.
 */
@DisplayName("Fulfillment Integration Tests")
public class FulfillmentIntegrationTest extends BaseIntegrationTest {

    private static final String ORDER_ID = "gid://shopify/Order/148977776";
    private static final String FULFILLMENT_ORDER_ID = "gid://shopify/FulfillmentOrder/1046000778";
    private static final String FULFILLMENT_ID = "gid://shopify/Fulfillment/1069019862";

    @Test
    @DisplayName("Should read a fulfillment order with sub-selections of its objects")
    void testGetFulfillmentOrder() throws Exception {
        enqueueFixture("admin-graphql/fulfillment/fulfillment-order.json");

        StepVerifier.create(shopifyApi.getFulfillmentGraphQL().getFulfillmentOrder(shop, ACCESS_TOKEN, FULFILLMENT_ORDER_ID))
            .assertNext(fulfillmentOrder -> {
                assertThat(fulfillmentOrder.getId()).isEqualTo(FULFILLMENT_ORDER_ID);
                assertThat(fulfillmentOrder.getStatus()).isEqualTo("IN_PROGRESS");
                assertThat(fulfillmentOrder.getRequestStatus()).isEqualTo("ACCEPTED");
                assertThat(fulfillmentOrder.getAssignedLocation().path("location").path("id").asText())
                    .isEqualTo("gid://shopify/Location/124656943");
                assertThat(fulfillmentOrder.getDestination().path("countryCode").asText()).isEqualTo("CA");
                JsonNode lineItem = fulfillmentOrder.getLineItems().path("edges").get(0).path("node");
                assertThat(lineItem.path("remainingQuantity").asInt()).isEqualTo(1);
                assertThat(lineItem.path("lineItem").path("id").asText()).isEqualTo("gid://shopify/LineItem/510711879");
                JsonNode fulfillment = fulfillmentOrder.getFulfillments().path("edges").get(0).path("node");
                assertThat(fulfillment.path("trackingInfo").get(0).path("company").asText()).isEqualTo("UPS");
                assertThat(fulfillmentOrder.getCreatedAt()).isEqualTo("2026-11-20T15:04:06Z");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        // Objects and connections need a selection in 2026-10
        assertThat(query(body)).contains("assignedLocation { name address1", "destination { id firstName",
            "lineItems(first: 50) { edges { node { id totalQuantity remainingQuantity",
            "fulfillments(first: 10) { edges { node { id status trackingInfo { number url company } } } }");
        assertThat(body.path("variables").path("id").asText()).isEqualTo(FULFILLMENT_ORDER_ID);
    }

    @Test
    @DisplayName("Should page through the fulfillment orders of an order")
    void testGetFulfillmentOrders() throws Exception {
        enqueueFixture("admin-graphql/fulfillment/order-fulfillment-orders.json");

        StepVerifier.create(shopifyApi.getFulfillmentGraphQL()
                .getFulfillmentOrders(shop, ACCESS_TOKEN, ORDER_ID, 2, "eyJsYXN0X2lkIjoxMDQ2MDAwNzc3fQ=="))
            .assertNext(connection -> {
                assertThat(connection.getEdges()).hasSize(2);
                FulfillmentOrder open = connection.getEdges().get(0).getNode();
                assertThat(open.getId()).isEqualTo(FULFILLMENT_ORDER_ID);
                assertThat(open.getStatus()).isEqualTo("OPEN");
                assertThat(open.getAssignedLocation().path("name").asText()).isEqualTo("Ottawa warehouse");
                assertThat(open.getDestination().path("email").asText()).isEqualTo("bob@example.com");
                assertThat(connection.getEdges().get(1).getNode().getStatus()).isEqualTo("CLOSED");
                assertThat(connection.getEdges().get(1).getCursor()).isEqualTo("eyJsYXN0X2lkIjoxMDQ2MDAwNzc5fQ==");
                assertThat(connection.getPageInfo().getHasNextPage()).isFalse();
                assertThat(connection.getPageInfo().getHasPreviousPage()).isTrue();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("order(id: $orderId) { fulfillmentOrders(first: $first, after: $after)");
        assertThat(body.path("variables").path("orderId").asText()).isEqualTo(ORDER_ID);
        assertThat(body.path("variables").path("first").asInt()).isEqualTo(2);
        assertThat(body.path("variables").path("after").asText()).isEqualTo("eyJsYXN0X2lkIjoxMDQ2MDAwNzc3fQ==");
    }

    @Test
    @DisplayName("Should create a fulfillment with fulfillmentCreate, not fulfillmentCreateV2")
    void testCreateFulfillment() throws Exception {
        enqueueFixture("admin-graphql/fulfillment/fulfillment-create.json");

        Map<String, String> trackingInfo = Map.of("number", "1Z001985YW99744790", "company", "UPS");

        StepVerifier.create(shopifyApi.getFulfillmentGraphQL().createFulfillment(shop, ACCESS_TOKEN, FULFILLMENT_ORDER_ID, trackingInfo))
            .assertNext(result -> {
                assertThat(result.path("fulfillment").path("id").asText()).isEqualTo(FULFILLMENT_ID);
                assertThat(result.path("fulfillment").path("status").asText()).isEqualTo("SUCCESS");
                assertThat(result.path("fulfillment").path("trackingInfo").get(0).path("number").asText()).isEqualTo("1Z001985YW99744790");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("mutation fulfillmentCreate($fulfillment: FulfillmentInput!)", "fulfillmentCreate(fulfillment: $fulfillment)");
        assertThat(query(body)).doesNotContain("fulfillmentCreateV2", "FulfillmentV2Input");
        JsonNode fulfillment = body.path("variables").path("fulfillment");
        assertThat(fulfillment.path("lineItemsByFulfillmentOrder")).hasSize(1);
        assertThat(fulfillment.path("lineItemsByFulfillmentOrder").get(0).path("fulfillmentOrderId").asText()).isEqualTo(FULFILLMENT_ORDER_ID);
        assertThat(fulfillment.path("trackingInfo").path("number").asText()).isEqualTo("1Z001985YW99744790");
        assertThat(fulfillment.path("trackingInfo").path("company").asText()).isEqualTo("UPS");
    }

    @Test
    @DisplayName("Should report userErrors of fulfillmentCreate as ShopifyApiException")
    void testCreateFulfillmentUserErrors() {
        enqueueFixture("admin-graphql/fulfillment/fulfillment-create-user-errors.json");

        StepVerifier.create(shopifyApi.getFulfillmentGraphQL().createFulfillment(shop, ACCESS_TOKEN, FULFILLMENT_ORDER_ID, null))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("does not have any fulfillable line items"))
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should update tracking with fulfillmentTrackingInfoUpdate, not the V2 mutation")
    void testUpdateTracking() throws Exception {
        enqueueFixture("admin-graphql/fulfillment/fulfillment-tracking-info-update.json");

        StepVerifier.create(shopifyApi.getFulfillmentGraphQL()
                .updateTracking(shop, ACCESS_TOKEN, FULFILLMENT_ID, Map.of("number", "9400111899223197428490", "company", "USPS")))
            .assertNext(result -> assertThat(result.path("fulfillment").path("trackingInfo").get(0).path("company").asText()).isEqualTo("USPS"))
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation fulfillmentTrackingInfoUpdate($fulfillmentId: ID!, $trackingInfoInput: FulfillmentTrackingInput!)",
            "fulfillmentTrackingInfoUpdate(fulfillmentId: $fulfillmentId, trackingInfoInput: $trackingInfoInput)");
        assertThat(query(body)).doesNotContain("fulfillmentTrackingInfoUpdateV2");
        assertThat(body.path("variables").path("fulfillmentId").asText()).isEqualTo(FULFILLMENT_ID);
        assertThat(body.path("variables").path("trackingInfoInput").path("number").asText()).isEqualTo("9400111899223197428490");
    }

    @Test
    @DisplayName("Should update REST tracking at fulfillments/{id}/update_tracking.json of the configured version")
    void testRestUpdateTrackingInfo() throws Exception {
        enqueueJson("""
            {"fulfillment":{"id":255858046,"order_id":450789469,"status":"success","tracking_company":"USPS",
             "tracking_number":"9400111899223197428490","tracking_numbers":["9400111899223197428490"],
             "tracking_url":"https://tools.usps.com/go/TrackConfirmAction?tLabels=9400111899223197428490",
             "tracking_urls":["https://tools.usps.com/go/TrackConfirmAction?tLabels=9400111899223197428490"],
             "created_at":"2026-12-08T09:00:00-05:00","updated_at":"2026-12-08T09:05:00-05:00"}}
            """);

        FulfillmentService.TrackingInfo trackingInfo = FulfillmentService.TrackingInfo.builder()
            .trackingNumbers(List.of("9400111899223197428490"))
            .trackingCompany("USPS")
            .notifyCustomer(true)
            .build();

        StepVerifier.create(shopifyApi.getFulfillment().updateTrackingInfo(shop, ACCESS_TOKEN, "450789469", "255858046", trackingInfo))
            .assertNext(fulfillment -> {
                // The REST resource sends the status in lower case
                assertThat(fulfillment.getStatus()).isEqualTo(FulfillmentStatus.SUCCESS);
                assertThat(fulfillment.isCompleted()).isTrue();
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        // Not under orders/{id}, and with one version prefix
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/fulfillments/255858046/update_tracking.json");
        JsonNode fulfillment = json(request).path("fulfillment");
        assertThat(fulfillment.path("tracking_info").path("number").asText()).isEqualTo("9400111899223197428490");
        assertThat(fulfillment.path("tracking_info").path("company").asText()).isEqualTo("USPS");
        assertThat(fulfillment.path("notify_customer").asBoolean()).isTrue();
    }
}
