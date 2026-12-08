package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a delivery policy for a selling plan.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanDeliveryPolicy {

    @JsonProperty("interval")
    private SellingPlanInterval interval;

    @JsonProperty("intervalCount")
    private Integer intervalCount;
}
