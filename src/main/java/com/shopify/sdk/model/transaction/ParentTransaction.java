package com.shopify.sdk.model.transaction;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Reference to a parent transaction.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ParentTransaction {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("kind")
    private TransactionKind kind;
}
