package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for StorefrontProduct in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontProductEdge {

    @JsonProperty("node")
    private StorefrontProduct node;

    @JsonProperty("cursor")
    private String cursor;
}
