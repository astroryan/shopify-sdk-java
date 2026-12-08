package com.shopify.sdk.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.Connection;
import com.shopify.sdk.model.common.ID;
import com.shopify.sdk.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a refund in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Refund {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("note")
    private String note;

    @JsonProperty("totalRefundedSet")
    private MoneyBag totalRefundedSet;

    @JsonProperty("refundLineItems")
    private RefundLineItemConnection refundLineItems;

    @JsonProperty("transactions")
    private Connection<RefundTransaction> transactions;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;

    @JsonProperty("updatedAt")
    private OffsetDateTime updatedAt;
}
