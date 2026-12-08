package com.shopify.sdk.model.payment;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import com.shopify.sdk.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a payment dispute in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PaymentDispute {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("amount")
    private MoneyV2 amount;

    @JsonProperty("evidenceDueBy")
    private OffsetDateTime evidenceDueBy;

    @JsonProperty("evidenceSentOn")
    private OffsetDateTime evidenceSentOn;

    @JsonProperty("finalizedOn")
    private OffsetDateTime finalizedOn;

    @JsonProperty("initiatedAt")
    private OffsetDateTime initiatedAt;

    @JsonProperty("reasonDetails")
    private DisputeReasonDetails reasonDetails;

    @JsonProperty("status")
    private DisputeStatus status;

    @JsonProperty("type")
    private DisputeType type;
}
