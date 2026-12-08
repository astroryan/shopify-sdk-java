package io.github.astroryan.commerce.shopify.model.refund;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a collection of monetary amounts in shop and presentment currencies.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MoneyBag {

    @JsonProperty("shopMoney")
    private MoneyV2 shopMoney;

    @JsonProperty("presentmentMoney")
    private MoneyV2 presentmentMoney;
}
