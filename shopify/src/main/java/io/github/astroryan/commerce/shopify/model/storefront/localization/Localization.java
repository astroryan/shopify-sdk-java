package io.github.astroryan.commerce.shopify.model.storefront.localization;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents localization settings in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Localization {

    @JsonProperty("availableCountries")
    private List<Country> availableCountries;

    @JsonProperty("availableLanguages")
    private List<Language> availableLanguages;

    @JsonProperty("country")
    private Country country;

    @JsonProperty("language")
    private Language language;

    @Deprecated // Deprecated by Shopify: This `market` field will be removed in a future version of the API.
    @JsonProperty("market")
    private StorefrontMarket market;
}
