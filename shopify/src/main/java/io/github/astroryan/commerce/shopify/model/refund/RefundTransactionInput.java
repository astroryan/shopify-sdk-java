package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Input for refund transaction.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RefundTransactionInput {

    @JsonProperty("parentId")
    private String parentId;

    @JsonProperty("amount")
    private BigDecimal amount;

    @JsonProperty("gateway")
    private String gateway;

    @JsonProperty("kind")
    private String kind;
}
