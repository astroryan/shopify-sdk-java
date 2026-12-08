package com.shopify.sdk.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.Edge;
import com.shopify.sdk.model.metafield.Metafield;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a customer metafield connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CustomerMetafieldEdge extends Edge<Metafield> {

    /**
     * The item at the end of the edge.
     */
    @JsonProperty("node")
    private Metafield node;

    /**
     * A cursor for use in pagination.
     */
    @JsonProperty("cursor")
    private String cursor;
}
