package io.github.astroryan.commerce.shopify.model.storefront.localization;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a country in localization.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Country {

    @JsonProperty("isoCode")
    private String isoCode;

    @JsonProperty("name")
    private String name;

    @JsonProperty("currency")
    private Currency currency;

    @JsonProperty("availableLanguages")
    private List<Language> availableLanguages;

    @JsonProperty("unitSystem")
    private String unitSystem;

    @Deprecated // Deprecated by Shopify: This `market` field will be removed in a future version of the API.
    @JsonProperty("market")
    private StorefrontMarket market;
}
