package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyInput;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for setting a price in a price list.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceListPriceInput {

    @JsonProperty("variantId")
    private String variantId;

    @JsonProperty("price")
    private MoneyInput price;

    @JsonProperty("compareAtPrice")
    private MoneyInput compareAtPrice;
}
