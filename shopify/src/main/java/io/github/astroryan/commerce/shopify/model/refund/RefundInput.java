package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * Input for creating a refund.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefundInput {

    @JsonProperty("orderId")
    private String orderId;

    @JsonProperty("note")
    private String note;

    @JsonProperty("notify")
    private Boolean notify;

    @JsonProperty("shipping")
    private RefundShippingInput shipping;

    @JsonProperty("refundLineItems")
    private List<RefundLineItemInput> refundLineItems;

    @JsonProperty("transactions")
    private List<RefundTransactionInput> transactions;
}
