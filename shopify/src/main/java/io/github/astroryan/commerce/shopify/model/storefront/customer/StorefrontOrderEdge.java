package io.github.astroryan.commerce.shopify.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.order.StorefrontOrder;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for StorefrontOrder in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontOrderEdge {

    @JsonProperty("node")
    private StorefrontOrder node;

    @JsonProperty("cursor")
    private String cursor;
}
