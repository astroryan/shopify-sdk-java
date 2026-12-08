package io.github.astroryan.commerce.shopify.model.payment;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Details about the reason for a dispute.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DisputeReasonDetails {

    @JsonProperty("reason")
    private DisputeReason reason;

    @JsonProperty("networkReasonCode")
    private String networkReasonCode;
}
