package io.github.astroryan.commerce.shopify.model.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A value of a product option.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductOptionValue {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the product option value.
     */
    @JsonProperty("name")
    private String name;

    /**
     * Whether the product option value has any linked variants.
     */
    @JsonProperty("hasVariants")
    private Boolean hasVariants;

    /**
     * The value of the linked metafield, when the option is linked to one.
     */
    @JsonProperty("linkedMetafieldValue")
    private String linkedMetafieldValue;
}
