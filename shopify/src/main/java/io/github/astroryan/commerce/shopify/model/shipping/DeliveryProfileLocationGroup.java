package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.location.Location;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a location group in a delivery profile.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryProfileLocationGroup {

    /**
     * The locations in this group.
     */
    @JsonProperty("locationGroup")
    private DeliveryLocationGroup locationGroup;

    /**
     * The zones defined for this location group.
     */
    @JsonProperty("locationGroupZones")
    private DeliveryLocationGroupZoneConnection locationGroupZones;
}
