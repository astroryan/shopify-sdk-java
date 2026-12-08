package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents the cost of a cart line item.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartLineCost {

    @JsonProperty("totalAmount")
    private MoneyV2 totalAmount;

    @JsonProperty("subtotalAmount")
    private MoneyV2 subtotalAmount;

    @JsonProperty("amountPerQuantity")
    private MoneyV2 amountPerQuantity;

    @JsonProperty("compareAtAmountPerQuantity")
    private MoneyV2 compareAtAmountPerQuantity;
}
