package com.shopify.sdk.model.payment;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import com.shopify.sdk.model.common.ID;
import com.shopify.sdk.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a Shopify Payments account.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopifyPaymentsAccount {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("activated")
    private Boolean activated;

    @JsonProperty("country")
    private String country;

    @JsonProperty("onboardable")
    private Boolean onboardable;

    @Deprecated // Deprecated by Shopify: Use `chargeStatementDescriptors` instead.
    @JsonProperty("chargeStatementDescriptor")
    private String chargeStatementDescriptor;

    @JsonProperty("defaultCurrency")
    private String defaultCurrency;

    @JsonProperty("payoutStatementDescriptor")
    private String payoutStatementDescriptor;

    @JsonProperty("payoutSchedule")
    private PayoutSchedule payoutSchedule;

    @JsonProperty("balance")
    private List<MoneyV2> balance;

    /**
     * The statement descriptors used for charges ({@code default}, {@code prefix}).
     * Replaces {@code chargeStatementDescriptor}.
     */
    @JsonProperty("chargeStatementDescriptors")
    private JsonNode chargeStatementDescriptors;
}
