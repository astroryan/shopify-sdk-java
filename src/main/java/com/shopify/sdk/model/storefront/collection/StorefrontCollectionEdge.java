package com.shopify.sdk.model.storefront.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for StorefrontCollection in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontCollectionEdge {

    @JsonProperty("node")
    private StorefrontCollection node;

    @JsonProperty("cursor")
    private String cursor;
}
