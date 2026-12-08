package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Represents a selling plan in Shopify.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlan {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("name")
    private String name;

    @JsonProperty("description")
    private String description;

    @JsonProperty("options")
    private List<String> options;

    @JsonProperty("position")
    private Integer position;

    @JsonProperty("category")
    private SellingPlanCategory category;

    @JsonProperty("billingPolicy")
    private SellingPlanBillingPolicy billingPolicy;

    @JsonProperty("deliveryPolicy")
    private SellingPlanDeliveryPolicy deliveryPolicy;

    @JsonProperty("pricingPolicies")
    private List<SellingPlanPricingPolicy> pricingPolicies;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;
}
