package com.shopify.sdk.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Origin type for price list prices.
 */
public enum PriceListPriceOriginType {

    @JsonProperty("FIXED")
    FIXED,

    @JsonProperty("RELATIVE")
    RELATIVE
}
