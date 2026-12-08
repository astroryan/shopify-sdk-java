package io.github.astroryan.commerce.shopify.model.transaction;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a transaction in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Transaction {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("kind")
    private TransactionKind kind;

    @JsonProperty("status")
    private TransactionStatus status;

    @JsonProperty("gateway")
    private String gateway;

    @JsonProperty("amountSet")
    private TransactionAmountSet amountSet;

    @JsonProperty("fees")
    private java.util.List<TransactionFee> fees;

    @JsonProperty("test")
    private Boolean test;

    @JsonProperty("errorCode")
    private String errorCode;

    @JsonProperty("parentTransaction")
    private ParentTransaction parentTransaction;

    @JsonProperty("processedAt")
    private OffsetDateTime processedAt;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;
}
