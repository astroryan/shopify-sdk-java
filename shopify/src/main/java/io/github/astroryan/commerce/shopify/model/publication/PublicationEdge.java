package io.github.astroryan.commerce.shopify.model.publication;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a publication connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class PublicationEdge extends Edge<Publication> {

    @JsonProperty("node")
    private Publication node;

    @JsonProperty("cursor")
    private String cursor;
}
