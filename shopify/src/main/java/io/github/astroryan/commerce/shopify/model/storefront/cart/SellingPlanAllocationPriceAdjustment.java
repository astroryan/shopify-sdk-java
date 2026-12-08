package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a price adjustment for a selling plan allocation.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanAllocationPriceAdjustment {

    @JsonProperty("compareAtPrice")
    private MoneyV2 compareAtPrice;

    @JsonProperty("perDeliveryPrice")
    private MoneyV2 perDeliveryPrice;

    @JsonProperty("price")
    private MoneyV2 price;

    @JsonProperty("unitPrice")
    private MoneyV2 unitPrice;
}
