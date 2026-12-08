package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a selling plan group option.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanGroupOption {

    @JsonProperty("name")
    private String name;

    @JsonProperty("values")
    private List<String> values;
}
