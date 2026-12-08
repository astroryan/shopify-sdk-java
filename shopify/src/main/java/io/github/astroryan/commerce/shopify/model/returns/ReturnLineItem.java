package io.github.astroryan.commerce.shopify.model.returns;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a line item in a return.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ReturnLineItem {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("quantity")
    private Integer quantity;

    @Deprecated // Deprecated by Shopify: Use `returnReasonDefinition` instead.
    @JsonProperty("returnReason")
    private ReturnReason returnReason;

    @JsonProperty("returnReasonNote")
    private String returnReasonNote;

    @JsonProperty("customerNote")
    private String customerNote;

    @JsonProperty("fulfillmentLineItem")
    private FulfillmentLineItemReference fulfillmentLineItem;

    @JsonProperty("refundableQuantity")
    private Integer refundableQuantity;

    @JsonProperty("refundedQuantity")
    private Integer refundedQuantity;

    /**
     * The return reason definition ({@code id}, {@code handle}, {@code name}). Replaces {@code returnReason}.
     */
    @JsonProperty("returnReasonDefinition")
    private JsonNode returnReasonDefinition;
}
