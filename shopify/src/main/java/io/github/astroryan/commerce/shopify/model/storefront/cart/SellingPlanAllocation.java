package io.github.astroryan.commerce.shopify.model.storefront.cart;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a selling plan allocation for subscription products.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanAllocation {

    @JsonProperty("sellingPlan")
    private StorefrontSellingPlan sellingPlan;

    @JsonProperty("priceAdjustments")
    private List<SellingPlanAllocationPriceAdjustment> priceAdjustments;

    @JsonProperty("checkoutChargeAmount")
    private MoneyV2 checkoutChargeAmount;

    @JsonProperty("remainingBalanceChargeAmount")
    private MoneyV2 remainingBalanceChargeAmount;
}
