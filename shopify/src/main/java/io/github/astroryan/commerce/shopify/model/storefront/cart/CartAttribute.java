package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a cart attribute (key-value pair).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartAttribute {

    @JsonProperty("key")
    private String key;

    @JsonProperty("value")
    private String value;
}
