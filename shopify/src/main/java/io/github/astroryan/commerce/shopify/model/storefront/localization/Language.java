package io.github.astroryan.commerce.shopify.model.storefront.localization;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a language in localization.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Language {

    @JsonProperty("isoCode")
    private String isoCode;

    @JsonProperty("name")
    private String name;

    @JsonProperty("endonymName")
    private String endonymName;
}
