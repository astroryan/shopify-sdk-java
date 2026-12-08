package com.shopify.sdk.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a selling plan option.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanOption {

    @JsonProperty("name")
    private String name;

    @JsonProperty("value")
    private String value;
}
