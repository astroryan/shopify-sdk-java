package com.shopify.sdk.model.market;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import com.shopify.sdk.model.shop.ShopLocale;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Web presence settings for a market.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketWebPresence {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("domain")
    private MarketWebPresenceDomain domain;

    @JsonProperty("defaultLocale")
    private ShopLocale defaultLocale;

    @JsonProperty("alternateLocales")
    private java.util.List<ShopLocale> alternateLocales;

    @JsonProperty("subfolderSuffix")
    private String subfolderSuffix;
}
