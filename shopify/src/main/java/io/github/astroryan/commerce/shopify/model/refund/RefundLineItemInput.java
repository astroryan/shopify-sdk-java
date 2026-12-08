package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for refund line item.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefundLineItemInput {

    @JsonProperty("lineItemId")
    private String lineItemId;

    @JsonProperty("quantity")
    private Integer quantity;

    @JsonProperty("restockType")
    private RefundLineItemRestockType restockType;

    @JsonProperty("locationId")
    private String locationId;
}
