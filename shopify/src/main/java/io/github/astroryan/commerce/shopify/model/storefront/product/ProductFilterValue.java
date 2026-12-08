package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a filter value for products.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductFilterValue {

    @JsonProperty("id")
    private String id;

    @JsonProperty("label")
    private String label;

    @JsonProperty("count")
    private Integer count;

    @JsonProperty("input")
    private String input;
}
