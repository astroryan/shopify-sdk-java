package com.shopify.sdk.model.market;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Domain for market web presence.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketWebPresenceDomain {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("host")
    private String host;

    @JsonProperty("url")
    private String url;
}
