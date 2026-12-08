package io.github.astroryan.commerce.shopify.model.returns;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a return connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class ReturnEdge extends Edge<Return> {

    @JsonProperty("node")
    private Return node;

    @JsonProperty("cursor")
    private String cursor;
}
