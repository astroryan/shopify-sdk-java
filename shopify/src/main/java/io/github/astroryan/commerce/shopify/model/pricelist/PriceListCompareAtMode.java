package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Compare at price mode for price lists.
 */
public enum PriceListCompareAtMode {

    @JsonProperty("ADJUSTED")
    ADJUSTED,

    @JsonProperty("NULLIFY")
    NULLIFY
}
