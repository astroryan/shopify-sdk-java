package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a subscription contract in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SubscriptionContract {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("status")
    private SubscriptionContractStatus status;

    @JsonProperty("customer")
    private SubscriptionCustomer customer;

    @JsonProperty("nextBillingDate")
    private OffsetDateTime nextBillingDate;

    @JsonProperty("billingPolicy")
    private SellingPlanBillingPolicy billingPolicy;

    @JsonProperty("deliveryPolicy")
    private SellingPlanDeliveryPolicy deliveryPolicy;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;
}
