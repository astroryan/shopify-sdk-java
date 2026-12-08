package com.shopify.sdk.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.storefront.customer.StorefrontCustomer;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents the buyer identity for a cart.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CartBuyerIdentity {

    @JsonProperty("email")
    private String email;

    @JsonProperty("phone")
    private String phone;

    @JsonProperty("customer")
    private StorefrontCustomer customer;

    @JsonProperty("countryCode")
    private String countryCode;

    @Deprecated // Deprecated by Shopify: Use `cart.delivery` instead.
    @JsonProperty("deliveryAddressPreferences")
    private List<DeliveryAddressPreference> deliveryAddressPreferences;
}
