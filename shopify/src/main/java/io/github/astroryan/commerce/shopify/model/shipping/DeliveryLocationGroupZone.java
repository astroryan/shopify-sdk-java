package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a zone in a delivery location group.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryLocationGroupZone {

    /**
     * The zone.
     */
    @JsonProperty("zone")
    private DeliveryZone zone;

    /**
     * The method definitions for this zone.
     */
    @JsonProperty("methodDefinitions")
    private DeliveryMethodDefinitionConnection methodDefinitions;
}
