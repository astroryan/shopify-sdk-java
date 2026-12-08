package com.shopify.sdk.model.storefront.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.storefront.order.StorefrontOrder;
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
