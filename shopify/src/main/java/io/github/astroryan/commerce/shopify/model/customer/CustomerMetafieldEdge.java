package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import io.github.astroryan.commerce.shopify.model.metafield.Metafield;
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
