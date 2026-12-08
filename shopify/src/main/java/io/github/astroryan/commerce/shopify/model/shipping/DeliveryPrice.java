package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a delivery price.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryPrice {

    /**
     * The amount.
     */
    @JsonProperty("amount")
    private String amount;

    /**
     * The currency code.
     */
    @JsonProperty("currencyCode")
    private String currencyCode;
}
