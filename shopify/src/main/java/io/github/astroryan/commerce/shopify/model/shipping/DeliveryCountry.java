package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a country in a delivery zone.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryCountry {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The country code.
     */
    @JsonProperty("code")
    private DeliveryCountryCodeOrRestOfWorld code;

    /**
     * The country name.
     */
    @JsonProperty("name")
    private String name;

    /**
     * The provinces in the country.
     */
    @JsonProperty("provinces")
    private List<DeliveryProvince> provinces;
}
