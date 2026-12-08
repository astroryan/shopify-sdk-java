package io.github.astroryan.commerce.shopify.model.marketing;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Marketing tactic types.
 */
public enum MarketingTactic {

    @JsonProperty("ABANDONED_CART")
    ABANDONED_CART,

    @JsonProperty("AD")
    AD,

    @JsonProperty("AFFILIATE")
    AFFILIATE,

    @Deprecated // Not a value of MarketingTactic in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("DIRECT")
    DIRECT,

    @JsonProperty("LINK")
    LINK,

    @JsonProperty("LOYALTY")
    LOYALTY,

    @JsonProperty("MESSAGE")
    MESSAGE,

    @JsonProperty("NEWSLETTER")
    NEWSLETTER,

    @JsonProperty("NOTIFICATION")
    NOTIFICATION,

    @JsonProperty("POST")
    POST,

    @JsonProperty("RETARGETING")
    RETARGETING,

    @JsonProperty("SEO")
    SEO,

    @JsonProperty("STOREFRONT_APP")
    STOREFRONT_APP,

    @JsonProperty("TRANSACTIONAL")
    TRANSACTIONAL
}
