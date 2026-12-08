package io.github.astroryan.commerce.shopify.model.payment;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a payout schedule configuration.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PayoutSchedule {

    @JsonProperty("interval")
    private PayoutInterval interval;

    @JsonProperty("monthlyAnchor")
    private Integer monthlyAnchor;

    @JsonProperty("weeklyAnchor")
    private String weeklyAnchor;
}
