package io.github.astroryan.commerce.shopify.integration;

import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.billing.AppSubscription;
import io.github.astroryan.commerce.shopify.model.billing.input.AppSubscriptionInput;
import io.github.astroryan.commerce.shopify.model.billing.input.RecurringApplicationChargeInput;
import io.github.astroryan.commerce.shopify.model.billing.input.UsageRecordInput;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

/**
 * Billing through {@code ShopifyApi.getBilling()} against the mock server:
 * appSubscriptionCreate, appUsageRecordCreate, allSubscriptions and the REST recurring charge.
 */
@DisplayName("Billing Integration Tests")
public class BillingIntegrationTest extends BaseIntegrationTest {

    @Test
    @DisplayName("Should create an app subscription with AppSubscriptionLineItemInput and return the confirmation URL")
    void testCreateAppSubscription() throws Exception {
        enqueueFixture("admin-graphql/billing/app-subscription-create.json");

        AppSubscriptionInput.PricingDetailsInput recurring = new AppSubscriptionInput.PricingDetailsInput();
        recurring.setPricingModel("RECURRING");
        recurring.setPrice(new BigDecimal("10.00"));
        recurring.setInterval("monthly");
        AppSubscriptionInput.AppSubscriptionLineItemInput recurringItem = new AppSubscriptionInput.AppSubscriptionLineItemInput();
        recurringItem.setPricingDetails(recurring);

        AppSubscriptionInput.PricingDetailsInput usage = new AppSubscriptionInput.PricingDetailsInput();
        usage.setPricingModel("USAGE");
        usage.setCappedAmount(new BigDecimal("20.00"));
        usage.setTerms("$1 for 100 emails");
        AppSubscriptionInput.AppSubscriptionLineItemInput usageItem = new AppSubscriptionInput.AppSubscriptionLineItemInput();
        usageItem.setPricingDetails(usage);

        AppSubscriptionInput input = new AppSubscriptionInput();
        input.setName("Super Duper Recurring Plan");
        input.setReturnUrl("https://app.example.com/billing/return");
        input.setTrialDays(7);
        input.setTest(true);
        input.setLineItems(List.of(recurringItem, usageItem));

        StepVerifier.create(shopifyApi.getBilling().createAppSubscription(shop, ACCESS_TOKEN, input))
            .assertNext(subscription -> {
                assertThat(subscription.getId()).isEqualTo("gid://shopify/AppSubscription/1029266950");
                assertThat(subscription.getName()).isEqualTo("Super Duper Recurring Plan");
                assertThat(subscription.getStatus()).isEqualTo("PENDING");
                assertThat(subscription.isPending()).isTrue();
                assertThat(subscription.getTrialDays()).isEqualTo(7);
                assertThat(subscription.getReturnUrl()).isEqualTo("https://app.example.com/billing/return");
                assertThat(subscription.getTest()).isTrue();
                assertThat(subscription.getCreatedAt()).hasToString("2026-12-08T09:00:00Z");
                // The merchant must open this URL to approve the charge
                assertThat(subscription.getConfirmationUrl()).contains("/confirm_recurring_application_charge");
                // The pricing of the line item plans, in the flat shape of the DTO
                assertThat(subscription.getPrice()).isEqualByComparingTo("10.0");
                assertThat(subscription.getCappedAmount()).isEqualByComparingTo("20.0");
                assertThat(subscription.getTerms()).isEqualTo("$1 for 100 emails");
                assertThat(subscription.getCurrencyCode()).isEqualTo("USD");
                assertThat(subscription.getLineItems()).hasSize(2);
                assertThat(subscription.getLineItems().get(0).getPlan()).isEqualTo("AppRecurringPricing");
                assertThat(subscription.getLineItems().get(1).getPlan()).isEqualTo("AppUsagePricing");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "mutation appSubscriptionCreate($name: String!, $lineItems: [AppSubscriptionLineItemInput!]!, $returnUrl: URL!",
            "appSubscriptionCreate(name: $name, lineItems: $lineItems, returnUrl: $returnUrl, trialDays: $trialDays, test: $test, replacementBehavior: $replacementBehavior)",
            "confirmationUrl");

        JsonNode variables = body.path("variables");
        assertThat(variables.path("name").asText()).isEqualTo("Super Duper Recurring Plan");
        assertThat(variables.path("returnUrl").asText()).isEqualTo("https://app.example.com/billing/return");
        assertThat(variables.path("trialDays").asInt()).isEqualTo(7);
        assertThat(variables.path("test").asBoolean()).isTrue();
        assertThat(variables.has("replacementBehavior")).isFalse();

        JsonNode lineItems = variables.path("lineItems");
        assertThat(lineItems).hasSize(2);
        JsonNode recurringDetails = lineItems.get(0).path("plan").path("appRecurringPricingDetails");
        assertThat(recurringDetails.path("price").path("amount").decimalValue()).isEqualByComparingTo("10.00");
        assertThat(recurringDetails.path("price").path("currencyCode").asText()).isEqualTo("USD");
        // "monthly" of the old REST-shaped input is sent as the AppPricingInterval value
        assertThat(recurringDetails.path("interval").asText()).isEqualTo("EVERY_30_DAYS");
        assertThat(lineItems.get(0).path("plan").has("appUsagePricingDetails")).isFalse();
        JsonNode usageDetails = lineItems.get(1).path("plan").path("appUsagePricingDetails");
        assertThat(usageDetails.path("cappedAmount").path("amount").decimalValue()).isEqualByComparingTo("20.00");
        assertThat(usageDetails.path("terms").asText()).isEqualTo("$1 for 100 emails");
        // Not the REST shape that the mutation cannot accept
        assertThat(lineItems.get(0).has("pricing_details")).isFalse();
        assertThat(lineItems.get(0).has("pricingDetails")).isFalse();
    }

    @Test
    @DisplayName("Should report userErrors of appSubscriptionCreate as ShopifyApiException")
    void testCreateAppSubscriptionUserErrors() {
        enqueueFixture("admin-graphql/billing/app-subscription-create-user-errors.json");

        AppSubscriptionInput.PricingDetailsInput recurring = new AppSubscriptionInput.PricingDetailsInput();
        recurring.setPrice(new BigDecimal("10.00"));
        AppSubscriptionInput.AppSubscriptionLineItemInput lineItem = new AppSubscriptionInput.AppSubscriptionLineItemInput();
        lineItem.setPricingDetails(recurring);
        AppSubscriptionInput input = new AppSubscriptionInput();
        input.setName("Plan");
        input.setReturnUrl("not a url");
        input.setLineItems(List.of(lineItem));

        StepVerifier.create(shopifyApi.getBilling().createAppSubscription(shop, ACCESS_TOKEN, input))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("Return url is invalid"))
            .verify(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(1);
    }

    @Test
    @DisplayName("Should report userErrors of appUsageRecordCreate as ShopifyApiException")
    void testCreateUsageRecordUserErrors() {
        enqueueJson("""
            {"data":{"appUsageRecordCreate":{"appUsageRecord":null,
             "userErrors":[{"field":null,"message":"Total price exceeds balance remaining"}]}}}
            """);

        UsageRecordInput input = new UsageRecordInput();
        input.setDescription("Super Mega Plan 1000 emails");
        input.setPrice(new BigDecimal("500.00"));

        StepVerifier.create(shopifyApi.getBilling().createUsageRecord(shop, ACCESS_TOKEN, "gid://shopify/AppSubscriptionLineItem/1", input))
            .expectErrorSatisfies(error -> assertThat(error)
                .isInstanceOf(ShopifyApiException.class)
                .hasMessageContaining("Total price exceeds balance remaining"))
            .verify(TIMEOUT);
    }

    @Test
    @DisplayName("Should create a usage record with an idempotency key")
    void testCreateUsageRecord() throws Exception {
        enqueueFixture("admin-graphql/billing/app-usage-record-create.json");

        UsageRecordInput input = new UsageRecordInput();
        input.setDescription("Super Mega Plan 1000 emails");
        input.setPrice(new BigDecimal("1.00"));

        StepVerifier.create(shopifyApi.getBilling().createUsageRecord(shop, ACCESS_TOKEN,
                "gid://shopify/AppSubscriptionLineItem/1029266950?v=1&index=1", input))
            .assertNext(record -> {
                assertThat(record.getId()).isEqualTo("gid://shopify/AppUsageRecord/1071380254");
                assertThat(record.getDescription()).isEqualTo("Super Mega Plan 1000 emails");
                assertThat(record.getPrice()).isEqualByComparingTo("1.0");
                assertThat(record.getCurrencyCode()).isEqualTo("USD");
                assertThat(record.getCreatedAt()).hasToString("2026-12-08T09:00:00Z");
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains(
            "appUsageRecordCreate(subscriptionLineItemId: $subscriptionLineItemId, description: $description, price: $price, idempotencyKey: $idempotencyKey)",
            "appUsageRecord { id description price { amount currencyCode } createdAt }");
        JsonNode variables = body.path("variables");
        assertThat(variables.path("subscriptionLineItemId").asText()).isEqualTo("gid://shopify/AppSubscriptionLineItem/1029266950?v=1&index=1");
        assertThat(variables.path("description").asText()).isEqualTo("Super Mega Plan 1000 emails");
        assertThat(variables.path("price").path("amount").decimalValue()).isEqualByComparingTo("1.00");
        assertThat(variables.path("price").path("currencyCode").asText()).isEqualTo("USD");
        // The client retries after a 429 or a throttle; the key keeps a retry from charging twice
        assertThatCode(() -> UUID.fromString(variables.path("idempotencyKey").asText())).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Should send the same idempotency key when a usage record request is retried")
    void testUsageRecordRetryKeepsIdempotencyKey() throws Exception {
        enqueueFixture("admin-graphql/errors/throttled.json");
        enqueueFixture("admin-graphql/billing/app-usage-record-create.json");

        UsageRecordInput input = new UsageRecordInput();
        input.setDescription("Super Mega Plan 1000 emails");
        input.setPrice(new BigDecimal("1.00"));

        shopifyApi.getBilling().createUsageRecord(shop, ACCESS_TOKEN, "gid://shopify/AppSubscriptionLineItem/1", input).block(TIMEOUT);

        assertThat(mockWebServer.getRequestCount()).isEqualTo(2);
        String firstKey = takeAdminGraphQLRequest().path("variables").path("idempotencyKey").asText();
        String retryKey = takeAdminGraphQLRequest().path("variables").path("idempotencyKey").asText();
        assertThat(retryKey).isNotBlank().isEqualTo(firstKey);
    }

    @Test
    @DisplayName("Should list app subscriptions from allSubscriptions, mapped to the flat DTO")
    void testGetAppSubscriptions() throws Exception {
        enqueueFixture("admin-graphql/billing/app-subscriptions.json");

        StepVerifier.create(shopifyApi.getBilling().getAppSubscriptions(shop, ACCESS_TOKEN, 2, null))
            .assertNext(connection -> {
                assertThat(connection.getAppSubscriptionEdges()).hasSize(2);
                assertThat(connection.getEdges()).hasSize(2);

                AppSubscription active = connection.getAppSubscriptionEdges().get(0).getNode();
                assertThat(active.getId()).isEqualTo("gid://shopify/AppSubscription/1029266950");
                // GraphQL returns the status in upper case
                assertThat(active.isActive()).isTrue();
                assertThat(active.getPrice()).isEqualByComparingTo("10.0");
                assertThat(active.getCurrencyCode()).isEqualTo("USD");
                assertThat(active.getTrialDays()).isEqualTo(7);
                assertThat(active.getCurrentPeriodEnd()).hasToString("2026-12-15T09:00:00Z");
                assertThat(active.getLineItems()).singleElement()
                    .satisfies(lineItem -> assertThat(lineItem.getPlan()).isEqualTo("AppRecurringPricing"));

                AppSubscription cancelled = connection.getAppSubscriptionEdges().get(1).getNode();
                assertThat(cancelled.isCancelled()).isTrue();
                assertThat(cancelled.getCappedAmount()).isEqualByComparingTo("100.0");
                assertThat(cancelled.getTerms()).isEqualTo("$1 for 100 emails");
                assertThat(connection.getAppSubscriptionEdges().get(1).getCursor()).isEqualTo("eyJsYXN0X2lkIjoxMDI5MjY2OTQ5fQ==");
                assertThat(connection.getPageInfo().getHasNextPage()).isFalse();
            })
            .expectComplete()
            .verify(TIMEOUT);

        JsonNode body = takeAdminGraphQLRequest();
        assertThat(query(body)).contains("currentAppInstallation { allSubscriptions(first: $first, after: $after)", "currentPeriodEnd");
        // AppInstallation has no appSubscriptions connection, and usage records are no longer selected
        assertThat(query(body)).doesNotContain("appSubscriptions(", "usageRecords");
        assertThat(body.path("variables").path("first").asInt()).isEqualTo(2);
    }

    @Test
    @DisplayName("Should create a REST recurring charge at the configured version")
    void testRestCreateRecurringCharge() throws Exception {
        enqueueFixture("rest/recurring-application-charge.json");

        RecurringApplicationChargeInput input = new RecurringApplicationChargeInput();
        input.setName("Super Duper Plan");
        input.setPrice(new BigDecimal("10.00"));
        input.setReturnUrl("https://app.example.com/billing/return");
        input.setCappedAmount(new BigDecimal("100.00"));
        input.setTerms("$1 for 1000 emails");
        input.setTest(true);

        StepVerifier.create(shopifyApi.getBilling().createRecurringCharge(shop, ACCESS_TOKEN, input))
            .assertNext(charge -> {
                assertThat(charge.getId()).isEqualTo("1029266947");
                assertThat(charge.getStatus()).isEqualTo("pending");
                assertThat(charge.getPrice()).isEqualByComparingTo("10.00");
                assertThat(charge.getCappedAmount()).isEqualByComparingTo("100.00");
                assertThat(charge.getConfirmationUrl()).contains("/confirm_recurring_application_charge");
                assertThat(charge.getDecoratedReturnUrl()).endsWith("charge_id=1029266947");
                assertThat(charge.getTest()).isTrue();
            })
            .expectComplete()
            .verify(TIMEOUT);

        RecordedRequest request = takeRequest();
        assertThat(request.getMethod()).isEqualTo("POST");
        // One version prefix; the service used to add /admin/api/2023-10 to the client's own prefix
        assertThat(request.getPath()).isEqualTo("/admin/api/2026-10/recurring_application_charges.json");
        JsonNode charge = json(request).path("recurring_application_charge");
        assertThat(charge.path("name").asText()).isEqualTo("Super Duper Plan");
        assertThat(charge.path("return_url").asText()).isEqualTo("https://app.example.com/billing/return");
        assertThat(charge.path("capped_amount").decimalValue()).isEqualByComparingTo("100.00");
        assertThat(charge.path("test").asBoolean()).isTrue();
    }
}
