package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a discount code applied to a cart.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartDiscountCode {

    @JsonProperty("code")
    private String code;

    @JsonProperty("applicable")
    private Boolean applicable;
}
