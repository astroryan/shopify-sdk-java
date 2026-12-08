package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a delivery rate provider.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryRateProvider {

    /**
     * The type of rate provider.
     */
    @JsonProperty("__typename")
    private String typeName;

    /**
     * The ID (for participant rate providers).
     */
    @JsonProperty("id")
    private ID id;

    /**
     * The fixed rate (for DeliveryRateDefinition).
     */
    @JsonProperty("price")
    private DeliveryPrice price;
}
