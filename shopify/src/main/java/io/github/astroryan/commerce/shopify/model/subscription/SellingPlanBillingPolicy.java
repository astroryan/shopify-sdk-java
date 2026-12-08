package io.github.astroryan.commerce.shopify.model.subscription;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a billing policy for a selling plan.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class SellingPlanBillingPolicy {

    @JsonProperty("interval")
    private SellingPlanInterval interval;

    @JsonProperty("intervalCount")
    private Integer intervalCount;

    @JsonProperty("minCycles")
    private Integer minCycles;

    @JsonProperty("maxCycles")
    private Integer maxCycles;
}
