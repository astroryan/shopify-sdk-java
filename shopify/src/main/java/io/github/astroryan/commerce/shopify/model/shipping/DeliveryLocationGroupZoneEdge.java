package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * An edge in a delivery location group zone connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryLocationGroupZoneEdge {

    /**
     * The zone.
     */
    @JsonProperty("node")
    private DeliveryLocationGroupZone node;

    /**
     * A cursor for use in pagination.
     */
    @JsonProperty("cursor")
    private String cursor;
}
