package io.github.astroryan.commerce.shopify.service.billing;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.astroryan.commerce.shopify.config.ShopifyObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import io.github.astroryan.commerce.shopify.client.ShopifyGraphQLClient;
import io.github.astroryan.commerce.shopify.client.ShopifyRestClient;
import io.github.astroryan.commerce.shopify.exception.ShopifyApiException;
import io.github.astroryan.commerce.shopify.model.billing.*;
import io.github.astroryan.commerce.shopify.model.billing.input.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class BillingService {
    
    private final ShopifyGraphQLClient graphQLClient;
    private final ShopifyRestClient restClient;
    @ShopifyObjectMapper
    private final ObjectMapper objectMapper;
    
    private static final String APP_SUBSCRIPTION_QUERY = """
        query getAppSubscriptions($first: Int, $after: String) {
            currentAppInstallation {
                allSubscriptions(first: $first, after: $after) {
                    edges {
                        cursor
                        node {
                            id
                            name
                            status
                            test
                            trialDays
                            returnUrl
                            createdAt
                            currentPeriodEnd
                            lineItems {
                                id
                                plan {
                                    pricingDetails {
                                        __typename
                                        ... on AppRecurringPricing {
                                            price {
                                                amount
                                                currencyCode
                                            }
                                            interval
                                        }
                                        ... on AppUsagePricing {
                                            cappedAmount {
                                                amount
                                                currencyCode
                                            }
                                            terms
                                        }
                                    }
                                }
                            }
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
        }
        """;
    
    private static final String CREATE_APP_SUBSCRIPTION_MUTATION = """
        mutation appSubscriptionCreate($name: String!, $lineItems: [AppSubscriptionLineItemInput!]!, $returnUrl: URL!, $trialDays: Int, $test: Boolean, $replacementBehavior: AppSubscriptionReplacementBehavior) {
            appSubscriptionCreate(name: $name, lineItems: $lineItems, returnUrl: $returnUrl, trialDays: $trialDays, test: $test, replacementBehavior: $replacementBehavior) {
                appSubscription {
                    id
                    name
                    status
                    test
                    trialDays
                    returnUrl
                    createdAt
                    lineItems {
                        id
                        plan {
                            pricingDetails {
                                __typename
                                ... on AppRecurringPricing {
                                    price {
                                        amount
                                        currencyCode
                                    }
                                }
                                ... on AppUsagePricing {
                                    cappedAmount {
                                        amount
                                        currencyCode
                                    }
                                    terms
                                }
                            }
                        }
                    }
                }
                confirmationUrl
                userErrors {
                    field
                    message
                }
            }
        }
        """;
    
    private static final String CANCEL_APP_SUBSCRIPTION_MUTATION = """
        mutation appSubscriptionCancel($id: ID!) {
            appSubscriptionCancel(id: $id) {
                appSubscription {
                    id
                    status
                }
                userErrors {
                    field
                    message
                }
            }
        }
        """;
    
    private static final String CREATE_USAGE_RECORD_MUTATION = """
        mutation appUsageRecordCreate($subscriptionLineItemId: ID!, $description: String!, $price: MoneyInput!, $idempotencyKey: String) {
            appUsageRecordCreate(subscriptionLineItemId: $subscriptionLineItemId, description: $description, price: $price, idempotencyKey: $idempotencyKey) {
                appUsageRecord {
                    id
                    description
                    price {
                        amount
                        currencyCode
                    }
                    createdAt
                }
                userErrors {
                    field
                    message
                }
            }
        }
        """;
    
    public Mono<AppSubscriptionConnection> getAppSubscriptions(String shop, String accessToken, Integer first, String after) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("first", first != null ? first : 10);
        if (after != null) {
            variables.put("after", after);
        }

        return graphQLClient.query(shop, accessToken, APP_SUBSCRIPTION_QUERY, variables)
            .map(response -> {
                try {
                    ObjectNode data = response.getData().get("currentAppInstallation").get("allSubscriptions").deepCopy();
                    for (JsonNode edge : data.path("edges")) {
                        ((ObjectNode) edge).set("node", flattenSubscription(edge.get("node")));
                    }
                    return objectMapper.convertValue(data, AppSubscriptionConnection.class);
                } catch (Exception e) {
                    log.error("Failed to parse app subscriptions response", e);
                    throw new RuntimeException("Failed to parse app subscriptions response", e);
                }
            });
    }
    
    public Mono<AppSubscription> createAppSubscription(String shop, String accessToken, AppSubscriptionInput input) {
        Map<String, Object> variables = new HashMap<>();
        variables.put("name", input.getName());
        variables.put("lineItems", input.getLineItems().stream().map(this::toLineItemInput).toList());
        variables.put("returnUrl", input.getReturnUrl());
        variables.put("trialDays", input.getTrialDays() != null ? input.getTrialDays() : 0);
        variables.put("test", input.getTest() != null ? input.getTest() : false);
        if (input.getReplacementBehavior() != null) {
            variables.put("replacementBehavior", input.getReplacementBehavior());
        }

        return graphQLClient.query(shop, accessToken, CREATE_APP_SUBSCRIPTION_MUTATION, variables)
            .map(response -> {
                try {
                    var payload = response.getData().get("appSubscriptionCreate");
                    checkUserErrors(payload);
                    ObjectNode data = flattenSubscription(payload.get("appSubscription"));
                    // The merchant approves the charge at this URL
                    data.set("confirmation_url", payload.get("confirmationUrl"));
                    return objectMapper.convertValue(data, AppSubscription.class);
                } catch (ShopifyApiException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Failed to parse create app subscription response", e);
                    throw new RuntimeException("Failed to parse create app subscription response", e);
                }
            });
    }
    
    public Mono<AppSubscription> cancelAppSubscription(String shop, String accessToken, String subscriptionId) {
        Map<String, Object> variables = Map.of("id", subscriptionId);
        
        return graphQLClient.query(shop, accessToken, CANCEL_APP_SUBSCRIPTION_MUTATION, variables)
            .map(response -> {
                try {
                    var payload = response.getData().get("appSubscriptionCancel");
                    checkUserErrors(payload);
                    var data = payload.get("appSubscription");
                    return objectMapper.convertValue(data, AppSubscription.class);
                } catch (ShopifyApiException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Failed to parse cancel app subscription response", e);
                    throw new RuntimeException("Failed to parse cancel app subscription response", e);
                }
            });
    }
    
    public Mono<UsageRecord> createUsageRecord(String shop, String accessToken, String subscriptionLineItemId, UsageRecordInput input) {
        Map<String, Object> priceInput = Map.of(
            "amount", input.getPrice(),
            "currencyCode", input.getCurrencyCode() != null ? input.getCurrencyCode() : "USD"
        );
        
        // The key lets Shopify drop the duplicate when the client retries the request
        Map<String, Object> variables = Map.of(
            "subscriptionLineItemId", subscriptionLineItemId,
            "description", input.getDescription(),
            "price", priceInput,
            "idempotencyKey", UUID.randomUUID().toString()
        );

        return graphQLClient.query(shop, accessToken, CREATE_USAGE_RECORD_MUTATION, variables)
            .map(response -> {
                try {
                    var payload = response.getData().get("appUsageRecordCreate");
                    checkUserErrors(payload);
                    var record = payload.get("appUsageRecord");
                    // The DTO holds the price as an amount with a separate currency code
                    ObjectNode data = objectMapper.createObjectNode();
                    data.set("id", record.get("id"));
                    data.set("description", record.get("description"));
                    data.set("price", record.path("price").get("amount"));
                    data.set("currency_code", record.path("price").get("currencyCode"));
                    data.set("created_at", record.get("createdAt"));
                    return objectMapper.convertValue(data, UsageRecord.class);
                } catch (ShopifyApiException e) {
                    throw e;
                } catch (Exception e) {
                    log.error("Failed to parse create usage record response", e);
                    throw new RuntimeException("Failed to parse create usage record response", e);
                }
            });
    }
    
    private void checkUserErrors(JsonNode payload) {
        JsonNode userErrors = payload.path("userErrors");
        if (userErrors.isArray() && userErrors.size() > 0) {
            throw new ShopifyApiException("Billing mutation failed: " + userErrors);
        }
    }

    // Builds an AppSubscriptionLineItemInput: the plan holds either recurring or usage pricing
    private Map<String, Object> toLineItemInput(AppSubscriptionInput.AppSubscriptionLineItemInput lineItem) {
        AppSubscriptionInput.PricingDetailsInput pricing = lineItem.getPricingDetails();
        boolean usage = "USAGE".equalsIgnoreCase(pricing.getPricingModel())
            || (pricing.getPricingModel() == null && pricing.getCappedAmount() != null);

        Map<String, Object> details = new HashMap<>();
        if (usage) {
            details.put("cappedAmount", Map.of("amount", pricing.getCappedAmount(), "currencyCode", "USD"));
            details.put("terms", pricing.getTerms());
            return Map.of("plan", Map.of("appUsagePricingDetails", details));
        }
        details.put("price", Map.of("amount", pricing.getPrice(), "currencyCode", "USD"));
        if (pricing.getInterval() != null) {
            String interval = pricing.getInterval().toUpperCase();
            details.put("interval", "MONTHLY".equals(interval) ? "EVERY_30_DAYS" : "YEARLY".equals(interval) ? "ANNUAL" : interval);
        }
        return Map.of("plan", Map.of("appRecurringPricingDetails", details));
    }

    // Maps a GraphQL AppSubscription node to the flat shape of the DTO: the pricing moves from the line item plans to the subscription
    private ObjectNode flattenSubscription(JsonNode node) {
        ObjectNode copy = node.deepCopy();
        JsonNode lineItems = copy.remove("lineItems");
        if (lineItems != null && lineItems.isArray()) {
            var items = copy.putArray("lineItems");
            for (JsonNode lineItem : lineItems) {
                JsonNode pricing = lineItem.path("plan").path("pricingDetails");
                ObjectNode item = items.addObject();
                item.set("id", lineItem.get("id"));
                item.set("plan", pricing.get("__typename"));
                if (pricing.has("price")) {
                    copy.set("price", pricing.get("price").get("amount"));
                    copy.set("currencyCode", pricing.get("price").get("currencyCode"));
                }
                if (pricing.has("cappedAmount")) {
                    copy.set("capped_amount", pricing.get("cappedAmount").get("amount"));
                    copy.set("currencyCode", pricing.get("cappedAmount").get("currencyCode"));
                    copy.set("terms", pricing.get("terms"));
                }
            }
        }
        return copy;
    }

    public Mono<RecurringApplicationCharge> createRecurringCharge(String shop, String accessToken, RecurringApplicationChargeInput input) {
        return restClient.post(shop, accessToken, "/recurring_application_charges.json",
            Map.of("recurring_application_charge", input))
            .map(response -> {
                try {
                    var data = response.get("recurring_application_charge");
                    return objectMapper.convertValue(data, RecurringApplicationCharge.class);
                } catch (Exception e) {
                    log.error("Failed to parse create recurring charge response", e);
                    throw new RuntimeException("Failed to parse create recurring charge response", e);
                }
            });
    }
    
    public Mono<RecurringApplicationCharge> getRecurringCharge(String shop, String accessToken, String chargeId) {
        return restClient.get(shop, accessToken, "/recurring_application_charges/" + chargeId + ".json")
            .map(response -> {
                try {
                    var data = response.get("recurring_application_charge");
                    return objectMapper.convertValue(data, RecurringApplicationCharge.class);
                } catch (Exception e) {
                    log.error("Failed to parse get recurring charge response", e);
                    throw new RuntimeException("Failed to parse get recurring charge response", e);
                }
            });
    }
    
    /**
     * @deprecated The REST activate endpoint no longer exists: Shopify activates a charge when the merchant
     *             approves it. This method only reads the charge; use
     *             {@link #getRecurringCharge(String, String, String)}.
     */
    @Deprecated
    public Mono<RecurringApplicationCharge> activateRecurringCharge(String shop, String accessToken, String chargeId) {
        return getRecurringCharge(shop, accessToken, chargeId);
    }

    public Mono<Void> cancelRecurringCharge(String shop, String accessToken, String chargeId) {
        return restClient.delete(shop, accessToken, "/recurring_application_charges/" + chargeId + ".json")
            .then();
    }

    public Mono<ApplicationCharge> createOneTimeCharge(String shop, String accessToken, ApplicationChargeInput input) {
        return restClient.post(shop, accessToken, "/application_charges.json",
            Map.of("application_charge", input))
            .map(response -> {
                try {
                    var data = response.get("application_charge");
                    return objectMapper.convertValue(data, ApplicationCharge.class);
                } catch (Exception e) {
                    log.error("Failed to parse create one-time charge response", e);
                    throw new RuntimeException("Failed to parse create one-time charge response", e);
                }
            });
    }
    
    public Mono<ApplicationCharge> getApplicationCharge(String shop, String accessToken, String chargeId) {
        return restClient.get(shop, accessToken, "/application_charges/" + chargeId + ".json")
            .map(response -> {
                try {
                    var data = response.get("application_charge");
                    return objectMapper.convertValue(data, ApplicationCharge.class);
                } catch (Exception e) {
                    log.error("Failed to parse get application charge response", e);
                    throw new RuntimeException("Failed to parse get application charge response", e);
                }
            });
    }
    
    /**
     * @deprecated The REST Admin API 2026-10 reference no longer documents creating application credits
     *             and names the Partner API mutation {@code appCreditCreate} as the way to create them.
     */
    @Deprecated
    public Mono<ApplicationCredit> createApplicationCredit(String shop, String accessToken, ApplicationCreditInput input) {
        return restClient.post(shop, accessToken, "/application_credits.json",
            Map.of("application_credit", input))
            .map(response -> {
                try {
                    var data = response.get("application_credit");
                    return objectMapper.convertValue(data, ApplicationCredit.class);
                } catch (Exception e) {
                    log.error("Failed to parse create application credit response", e);
                    throw new RuntimeException("Failed to parse create application credit response", e);
                }
            });
    }
}