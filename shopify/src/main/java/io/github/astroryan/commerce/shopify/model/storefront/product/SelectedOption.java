package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a selected option for a variant.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SelectedOption {

    @JsonProperty("name")
    private String name;

    @JsonProperty("value")
    private String value;
}
