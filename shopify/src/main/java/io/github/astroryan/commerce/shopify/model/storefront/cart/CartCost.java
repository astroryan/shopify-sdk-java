package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents the cost summary of a cart.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CartCost {

    @JsonProperty("totalAmount")
    private MoneyV2 totalAmount;

    @JsonProperty("subtotalAmount")
    private MoneyV2 subtotalAmount;

    @Deprecated // Deprecated by Shopify: Tax and duty amounts are no longer available and will be removed in a future version.
    @JsonProperty("totalTaxAmount")
    private MoneyV2 totalTaxAmount;

    @Deprecated // Deprecated by Shopify: Tax and duty amounts are no longer available and will be removed in a future version.
    @JsonProperty("totalDutyAmount")
    private MoneyV2 totalDutyAmount;

    @JsonProperty("checkoutChargeAmount")
    private MoneyV2 checkoutChargeAmount;
}
