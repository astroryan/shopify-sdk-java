package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.storefront.cart.StorefrontSellingPlan;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a selling plan group in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class StorefrontSellingPlanGroup {

    @JsonProperty("name")
    private String name;

    @JsonProperty("appName")
    private String appName;

    @JsonProperty("options")
    private List<SellingPlanGroupOption> options;

    @JsonProperty("sellingPlans")
    private SellingPlanConnection sellingPlans;
}
