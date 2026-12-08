package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a line item in a refund.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefundLineItem {

    @JsonProperty("lineItem")
    private RefundedLineItem lineItem;

    @JsonProperty("quantity")
    private Integer quantity;

    @JsonProperty("restockType")
    private RefundLineItemRestockType restockType;

    @JsonProperty("restocked")
    private Boolean restocked;

    @JsonProperty("subtotalSet")
    private MoneyBag subtotalSet;

    @JsonProperty("totalTaxSet")
    private MoneyBag totalTaxSet;
}
