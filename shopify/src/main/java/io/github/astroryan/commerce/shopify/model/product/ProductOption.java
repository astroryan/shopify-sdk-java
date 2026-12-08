package io.github.astroryan.commerce.shopify.model.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * A product option such as size or color.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductOption {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The product option's name.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The product option's position.
     */
    @JsonProperty("position")
    private Integer position;

    /**
     * The names of the option values that are assigned to a variant.
     */
    @JsonProperty("values")
    private List<String> values;

    /**
     * All option values, including the ones that no variant uses.
     */
    @JsonProperty("optionValues")
    private List<ProductOptionValue> optionValues;
}
