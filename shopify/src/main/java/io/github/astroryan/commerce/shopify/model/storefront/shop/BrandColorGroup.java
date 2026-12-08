package io.github.astroryan.commerce.shopify.model.storefront.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a brand color group.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class BrandColorGroup {

    @JsonProperty("background")
    private String background;

    @JsonProperty("foreground")
    private String foreground;
}
