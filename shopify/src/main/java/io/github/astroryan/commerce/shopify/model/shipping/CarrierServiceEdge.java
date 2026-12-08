package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a carrier service connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class CarrierServiceEdge extends Edge<CarrierService> {

    /**
     * The item at the end of the edge.
     */
    @JsonProperty("node")
    private CarrierService node;

    /**
     * A cursor for use in pagination.
     */
    @JsonProperty("cursor")
    private String cursor;
}
