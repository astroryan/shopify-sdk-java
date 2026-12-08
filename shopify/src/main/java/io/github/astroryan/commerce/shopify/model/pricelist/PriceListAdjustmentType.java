package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Type of price list adjustment.
 */
public enum PriceListAdjustmentType {

    @JsonProperty("PERCENTAGE_DECREASE")
    PERCENTAGE_DECREASE,

    @JsonProperty("PERCENTAGE_INCREASE")
    PERCENTAGE_INCREASE
}
