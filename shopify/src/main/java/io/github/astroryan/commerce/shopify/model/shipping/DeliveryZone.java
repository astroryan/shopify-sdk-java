package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a delivery zone.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryZone {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the zone.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The countries in the zone.
     */
    @JsonProperty("countries")
    private List<DeliveryCountry> countries;
}
