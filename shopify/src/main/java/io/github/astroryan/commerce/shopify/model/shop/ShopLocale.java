package io.github.astroryan.commerce.shopify.model.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a shop locale.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopLocale {

    @JsonProperty("locale")
    private String locale;

    @JsonProperty("name")
    private String name;

    @JsonProperty("primary")
    private Boolean primary;

    @JsonProperty("published")
    private Boolean published;
}
