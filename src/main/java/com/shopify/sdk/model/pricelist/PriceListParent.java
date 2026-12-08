package com.shopify.sdk.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Parent price list adjustment settings.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PriceListParent {

    @JsonProperty("adjustment")
    private PriceListAdjustment adjustment;

    @JsonProperty("settings")
    private PriceListParentSettings settings;
}
