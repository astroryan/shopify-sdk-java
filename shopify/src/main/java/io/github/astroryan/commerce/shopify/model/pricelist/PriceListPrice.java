package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A price in a price list.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PriceListPrice {

    @JsonProperty("compareAtPrice")
    private MoneyV2 compareAtPrice;

    @JsonProperty("price")
    private MoneyV2 price;

    @JsonProperty("originType")
    private PriceListPriceOriginType originType;

    @JsonProperty("variant")
    private PriceListPriceVariant variant;
}
