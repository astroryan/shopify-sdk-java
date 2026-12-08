package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a country code or rest of world.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryCountryCodeOrRestOfWorld {

    /**
     * The country code (e.g., "US", "CA").
     */
    @JsonProperty("countryCode")
    private String countryCode;

    /**
     * Whether this represents "rest of world".
     */
    @JsonProperty("restOfWorld")
    private Boolean restOfWorld;
}
