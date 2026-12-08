package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents an order attribute (custom property).
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderAttribute {

    @JsonProperty("key")
    private String key;

    @JsonProperty("value")
    private String value;
}
