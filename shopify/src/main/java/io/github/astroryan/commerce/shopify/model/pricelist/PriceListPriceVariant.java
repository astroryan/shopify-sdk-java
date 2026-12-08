package com.shopify.sdk.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Product variant reference in a price list price.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PriceListPriceVariant {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("title")
    private String title;

    @JsonProperty("sku")
    private String sku;
}
