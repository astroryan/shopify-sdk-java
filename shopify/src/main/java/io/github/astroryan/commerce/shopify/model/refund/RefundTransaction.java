package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a transaction associated with a refund.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class RefundTransaction {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("kind")
    private String kind;

    @JsonProperty("status")
    private String status;

    @JsonProperty("gateway")
    private String gateway;

    @JsonProperty("amountSet")
    private MoneyBag amountSet;

    @JsonProperty("processedAt")
    private OffsetDateTime processedAt;
}
