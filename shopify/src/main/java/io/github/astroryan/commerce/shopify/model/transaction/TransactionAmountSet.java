package io.github.astroryan.commerce.shopify.model.transaction;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents the amount of a transaction in shop and presentment currencies.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionAmountSet {

    @JsonProperty("shopMoney")
    private MoneyV2 shopMoney;

    @JsonProperty("presentmentMoney")
    private MoneyV2 presentmentMoney;
}
