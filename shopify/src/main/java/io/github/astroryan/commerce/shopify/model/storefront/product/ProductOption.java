package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a product option (e.g., Color, Size).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ProductOption {

    @JsonProperty("id")
    private String id;

    @JsonProperty("name")
    private String name;

    @Deprecated // Deprecated by Shopify: Use `optionValues` instead.
    @JsonProperty("values")
    private List<String> values;
}
