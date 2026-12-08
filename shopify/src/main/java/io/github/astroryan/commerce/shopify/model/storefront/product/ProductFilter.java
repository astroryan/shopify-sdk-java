package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a filter for products.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductFilter {

    @JsonProperty("id")
    private String id;

    @JsonProperty("label")
    private String label;

    @JsonProperty("type")
    private String type;

    @JsonProperty("values")
    private List<ProductFilterValue> values;
}
