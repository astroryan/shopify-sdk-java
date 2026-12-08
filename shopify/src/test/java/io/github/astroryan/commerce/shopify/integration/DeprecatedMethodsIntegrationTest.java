package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.model.customer.MailingAddressInput;
import io.github.astroryan.commerce.shopify.model.returns.ReturnInput;
import io.github.astroryan.commerce.shopify.model.returns.ReturnLineItemInput;
import io.github.astroryan.commerce.shopify.model.returns.ReturnReason;
import io.github.astroryan.commerce.shopify.model.returns.ReturnStatus;
import io.github.astroryan.commerce.shopify.service.fulfillment.FulfillmentService;
import io.github.astroryan.commerce.shopify.service.location.LocationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Deprecated methods that cannot be served by API version 2026-10 must fail at once, with an
 * exception that names the replacement, and must not send a request that Shopify would reject.
 * Also covers returnCreate, whose replacement arguments belong to the same change.
 */
@DisplayName("Deprecated Method Integration Tests")
@SuppressWarnings("deprecation")
public class DeprecatedMethodsIntegrationTest extends BaseIntegrationTest {

    private void assertFailsWithoutRequest(Mono<?> call, Class<? extends Throwable> type, String replacement) {
        StepVerifier.create(call)
            .expectErrorSatisfies(error -> assertThat(error).isInstanceOf(type).hasMessageContaining(replacement))
            .verify(TIMEOUT);
        assertThat(mockWebServer.getRequestCount()).as("requests sent to Shopify").isZero();
    }

    @Test
    @DisplayName("Customer address update and delete without the customer ID should fail without a request")
    void testCustomerAddressMethods() {
        assertFailsWithoutRequest(
            shopifyApi.getCustomers().updateCustomerAddress(shop, ACCESS_TOKEN, "gid://shopify/MailingAddress/1", new MailingAddressInput()),
            UnsupportedOperationException.class, "updateCustomerAddress(shop, accessToken, customerId, addressId, address)");
        assertFailsWithoutRequest(
            shopifyApi.getCustomers().deleteCustomerAddress(shop, ACCESS_TOKEN, "gid://shopify/MailingAddress/1"),
            UnsupportedOperationException.class, "deleteCustomerAddress(shop, accessToken, customerId, addressId)");
    }

    @Test
    @DisplayName("Shop-wide getReturns should fail without a request")
    void testGetReturns() {
        assertFailsWithoutRequest(
            shopifyApi.getReturns().getReturns(shop, ACCESS_TOKEN, 10, null, null),
            UnsupportedOperationException.class, "getReturnsForOrder");
    }

    @Test
    @DisplayName("REST fulfillment creation, completion and opening should fail without a request")
    void testRestFulfillmentMethods() {
        assertFailsWithoutRequest(
            shopifyApi.getFulfillment().createFulfillment(shop, ACCESS_TOKEN, "450789469", new FulfillmentService.CreateFulfillmentRequest()),
            UnsupportedOperationException.class, "FulfillmentGraphQLService.createFulfillment");
        assertFailsWithoutRequest(
            shopifyApi.getFulfillment().completeFulfillment(shop, ACCESS_TOKEN, "450789469", "255858046"),
            UnsupportedOperationException.class, "complete.json no longer exists");
        assertFailsWithoutRequest(
            shopifyApi.getFulfillment().openFulfillment(shop, ACCESS_TOKEN, "450789469", "255858046"),
            UnsupportedOperationException.class, "open.json no longer exists");
        assertFailsWithoutRequest(
            shopifyApi.getRestOrders().createFulfillment(shop, ACCESS_TOKEN, "450789469", Map.of()),
            UnsupportedOperationException.class, "FulfillmentGraphQLService.createFulfillment");
    }

    @Test
    @DisplayName("REST location update should fail without a request")
    void testRestLocationUpdate() {
        assertFailsWithoutRequest(
            shopifyApi.getLocations().updateLocation(shop, ACCESS_TOKEN, "655441491", new LocationService.LocationUpdateRequest()),
            UnsupportedOperationException.class, "LocationGraphQLService.updateLocation");
    }

    @Test
    @DisplayName("Blog articles with a search query and delivery promise upsert by title should fail without a request")
    void testBlogAndDeliveryPromiseMethods() {
        assertFailsWithoutRequest(
            shopifyApi.getBlogs().getArticles(shop, ACCESS_TOKEN, "gid://shopify/Blog/1", 10, null, "title:news"),
            IllegalArgumentException.class, "no longer accepts a search query");
        assertFailsWithoutRequest(
            shopifyApi.getDeliveryPromises().upsertDeliveryPromiseProvider(shop, ACCESS_TOKEN, "Fast shipping", true),
            UnsupportedOperationException.class, "upsertDeliveryPromiseProviderForLocation");
    }

    @Test
    @DisplayName("returnCreate should take returnInput, without notifyCustomer and returnReason")
    void testCreateReturn() throws Exception {
        enqueueFixture("admin-graphql/returns/return-create.json");

        ReturnLineItemInput lineItem = new ReturnLineItemInput();
        lineItem.setFulfillmentLineItemId("gid://shopify/FulfillmentLineItem/820982911");
        lineItem.setQuantity(1);
        lineItem.setReturnReason(ReturnReason.SIZE_TOO_SMALL);
        lineItem.setReturnReasonDefinitionId("gid://shopify/ReturnReasonDefinition/3");
        lineItem.setReturnReasonNote("One size up, please");
        ReturnInput input = new ReturnInput();
        input.setOrderId("gid://shopify/Order/148977776");
        input.setNotifyCustomer(true);
        input.setReturnLineItems(List.of(lineItem));

        StepVerifier.create(shopifyApi.getReturns().createReturn(shop, ACCESS_TOKEN, input))
            .assertNext(created -> {
                assertThat(created.getId().getValue()).isEqualTo("gid://shopify/Return/945000954");
                assertThat(created.getName()).isEqualTo("#1136-R1");
                assertThat(created.getStatus()).isEqualTo(ReturnStatus.OPEN);
                assertThat(created.getTotalQuantity()).isEqualTo(1);
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("mutation returnCreate($returnInput: ReturnInput!)", "returnCreate(returnInput: $returnInput)");
        assertThat(body.path("variables").has("input")).isFalse();
        JsonNode sent = body.path("variables").path("returnInput");
        assertThat(sent.path("orderId").asText()).isEqualTo("gid://shopify/Order/148977776");
        // Not input fields in 2026-10
        assertThat(sent.has("notifyCustomer")).isFalse();
        JsonNode sentLineItem = sent.path("returnLineItems").get(0);
        assertThat(sentLineItem.has("returnReason")).isFalse();
        assertThat(sentLineItem.path("returnReasonDefinitionId").asText()).isEqualTo("gid://shopify/ReturnReasonDefinition/3");
        assertThat(sentLineItem.path("fulfillmentLineItemId").asText()).isEqualTo("gid://shopify/FulfillmentLineItem/820982911");
        assertThat(sentLineItem.path("quantity").asInt()).isEqualTo(1);
        assertThat(sentLineItem.path("returnReasonNote").asText()).isEqualTo("One size up, please");
    }
}
