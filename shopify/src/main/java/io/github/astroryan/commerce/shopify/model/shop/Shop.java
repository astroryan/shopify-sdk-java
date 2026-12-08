package io.github.astroryan.commerce.shopify.model.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a Shopify shop.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Shop {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("email")
    private String email;

    @JsonProperty("myshopifyDomain")
    private String myshopifyDomain;

    @JsonProperty("primaryDomain")
    private ShopDomain primaryDomain;

    @JsonProperty("currencyCode")
    private String currencyCode;

    @JsonProperty("currencyFormats")
    private CurrencyFormats currencyFormats;

    @JsonProperty("timezoneAbbreviation")
    private String timezoneAbbreviation;

    @JsonProperty("ianaTimezone")
    private String ianaTimezone;

    @JsonProperty("unitSystem")
    private String unitSystem;

    @JsonProperty("weightUnit")
    private String weightUnit;

    @JsonProperty("plan")
    private ShopPlan plan;

    @Deprecated // Deprecated by Shopify: Use `shopAddress` instead.
    @JsonProperty("billingAddress")
    private ShopAddress billingAddress;

    @JsonProperty("contactEmail")
    private String contactEmail;

    @JsonProperty("description")
    private String description;

    @JsonProperty("enabledPresentmentCurrencies")
    private List<String> enabledPresentmentCurrencies;

    @JsonProperty("features")
    private ShopFeatures features;

    @JsonProperty("createdAt")
    private DateTime createdAt;

    @JsonProperty("updatedAt")
    private DateTime updatedAt;

    /**
     * The address of the shop. Replaces {@code billingAddress}.
     */
    @JsonProperty("shopAddress")
    private ShopAddress shopAddress;
}
