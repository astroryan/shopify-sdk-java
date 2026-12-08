package io.github.astroryan.commerce.shopify.model.storefront.common;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents SEO information in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontSeo {

    @JsonProperty("title")
    private String title;

    @JsonProperty("description")
    private String description;
}
