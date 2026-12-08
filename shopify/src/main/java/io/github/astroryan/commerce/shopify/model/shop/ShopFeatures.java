package io.github.astroryan.commerce.shopify.model.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents shop features.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopFeatures {

    @JsonProperty("avalaraAvatax")
    private Boolean avalaraAvatax;

    @JsonProperty("branding")
    private String branding;

    @JsonProperty("captcha")
    private Boolean captcha;

    @Deprecated // Deprecated by Shopify: No longer required for external domains.
    @JsonProperty("captchaExternalDomains")
    private Boolean captchaExternalDomains;

    @JsonProperty("dynamicRemarketing")
    private Boolean dynamicRemarketing;

    @JsonProperty("giftCards")
    private Boolean giftCards;

    @JsonProperty("harmonizedSystemCode")
    private Boolean harmonizedSystemCode;

    @Deprecated // Deprecated by Shopify: All shops have international domains through Shopify Markets.
    @JsonProperty("internationalDomains")
    private Boolean internationalDomains;

    @Deprecated // Deprecated by Shopify: Use the `markets` field on `EntitlementsType`.
    @JsonProperty("internationalPriceOverrides")
    private Boolean internationalPriceOverrides;

    @Deprecated // Deprecated by Shopify: Use the `markets` field on `EntitlementsType`.
    @JsonProperty("internationalPriceRules")
    private Boolean internationalPriceRules;

    @JsonProperty("liveView")
    private Boolean liveView;

    @Deprecated // Not a field of ShopFeatures in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonProperty("multiLocation")
    private Boolean multiLocation;

    @Deprecated // Deprecated by Shopify: No longer supported.
    @JsonProperty("onboardingVisual")
    private Boolean onboardingVisual;

    @JsonProperty("reports")
    private Boolean reports;

    @JsonProperty("sellsSubscriptions")
    private Boolean sellsSubscriptions;

    @JsonProperty("showMetrics")
    private Boolean showMetrics;

    @JsonProperty("storefront")
    private Boolean storefront;
}
