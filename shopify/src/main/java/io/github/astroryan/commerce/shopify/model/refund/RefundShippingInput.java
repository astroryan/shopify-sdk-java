package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Input for refund shipping.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefundShippingInput {

    @JsonProperty("fullRefund")
    private Boolean fullRefund;

    // Used as RefundInput.shipping, which is the schema's ShippingRefundInput (amount, fullRefund)
    @JsonProperty("amount")
    private BigDecimal amount;
}
