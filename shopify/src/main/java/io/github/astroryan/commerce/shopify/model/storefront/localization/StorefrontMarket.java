package io.github.astroryan.commerce.shopify.model.storefront.localization;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a market in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontMarket {

    @JsonProperty("id")
    private String id;

    @JsonProperty("handle")
    private String handle;
}
