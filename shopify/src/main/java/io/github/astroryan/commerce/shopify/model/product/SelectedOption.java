package io.github.astroryan.commerce.shopify.model.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The option name and value that a product variant has selected.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SelectedOption {

    /**
     * The product option's name.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The product option's value.
     */
    @JsonProperty("value")
    private String value;

    /**
     * The product option value object.
     */
    @JsonProperty("optionValue")
    private ProductOptionValue optionValue;
}
