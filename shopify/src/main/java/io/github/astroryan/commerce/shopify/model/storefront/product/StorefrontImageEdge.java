package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.StorefrontImage;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for StorefrontImage in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontImageEdge {

    @JsonProperty("node")
    private StorefrontImage node;

    @JsonProperty("cursor")
    private String cursor;
}
