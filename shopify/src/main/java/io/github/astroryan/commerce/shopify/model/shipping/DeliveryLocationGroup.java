package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a delivery location group.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryLocationGroup {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The locations in this group.
     */
    @JsonProperty("locations")
    private DeliveryLocationConnection locations;
}
