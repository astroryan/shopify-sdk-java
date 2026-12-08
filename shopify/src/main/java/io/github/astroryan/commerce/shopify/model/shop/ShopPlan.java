package io.github.astroryan.commerce.shopify.model.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a shop plan.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShopPlan {

    @Deprecated // Deprecated by Shopify: Use `publicDisplayName` instead.
    @JsonProperty("displayName")
    private String displayName;

    @JsonProperty("partnerDevelopment")
    private Boolean partnerDevelopment;

    @JsonProperty("shopifyPlus")
    private Boolean shopifyPlus;

    /**
     * The public display name of the plan. Replaces {@code displayName}.
     */
    @JsonProperty("publicDisplayName")
    private String publicDisplayName;
}
