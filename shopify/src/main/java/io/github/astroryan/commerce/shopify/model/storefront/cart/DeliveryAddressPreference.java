package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.common.MailingAddress;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a delivery address preference.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DeliveryAddressPreference {

    @JsonProperty("deliveryAddress")
    private MailingAddress deliveryAddress;
}
