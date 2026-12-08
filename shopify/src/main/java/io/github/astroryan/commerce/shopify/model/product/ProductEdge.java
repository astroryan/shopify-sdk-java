package io.github.astroryan.commerce.shopify.model.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An auto-generated type which holds one Product and a cursor during pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ProductEdge extends Edge<Product> {
    
    /**
     * The item at the end of ProductEdge.
     */
    @JsonProperty("node")
    private Product node;
    
    /**
     * A cursor for use in pagination.
     */
    @JsonProperty("cursor")
    private String cursor;
}