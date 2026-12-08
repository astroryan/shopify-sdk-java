package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Connection;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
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
