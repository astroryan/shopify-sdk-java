package com.shopify.sdk.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a discount allocation on a cart or cart line.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartDiscountAllocation {

    @JsonProperty("discountedAmount")
    private MoneyV2 discountedAmount;

    @JsonProperty("title")
    private String title;

    @JsonProperty("code")
    private String code;
}
