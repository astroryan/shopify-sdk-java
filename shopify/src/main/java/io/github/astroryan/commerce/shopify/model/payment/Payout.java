package io.github.astroryan.commerce.shopify.model.payment;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a payout in Shopify Payments.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Payout {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("issuedAt")
    private OffsetDateTime issuedAt;

    @JsonProperty("net")
    private MoneyV2 net;

    @JsonProperty("gross")
    private MoneyV2 gross;

    @JsonProperty("status")
    private PayoutStatus status;

    @JsonProperty("transactionType")
    private String transactionType;
}
