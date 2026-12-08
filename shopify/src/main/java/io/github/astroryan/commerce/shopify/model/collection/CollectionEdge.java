package io.github.astroryan.commerce.shopify.model.collection;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a collection connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CollectionEdge extends Edge<Collection> {

    @JsonProperty("node")
    private Collection node;

    @JsonProperty("cursor")
    private String cursor;
}
