package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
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
