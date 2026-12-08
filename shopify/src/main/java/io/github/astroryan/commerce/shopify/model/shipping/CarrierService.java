package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a carrier service in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CarrierService {

    /**
     * A globally-unique identifier.
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The name of the carrier service.
     */
    @JsonProperty("name")
    private String name;

    /**
     * Whether the carrier service is active.
     */
    @JsonProperty("active")
    private Boolean active;

    /**
     * The URL for the carrier service's callback.
     */
    @JsonProperty("callbackUrl")
    private String callbackUrl;

    /**
     * The format of the carrier service's callback response.
     */
    @JsonProperty("carrierServiceType")
    private CarrierServiceType carrierServiceType;

    /**
     * Whether the carrier service provides tracking numbers.
     */
    @JsonProperty("supportsServiceDiscovery")
    private Boolean supportsServiceDiscovery;
}
