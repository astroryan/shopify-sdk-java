package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The customer's email marketing consent state.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerEmailMarketingConsentState {

    /**
     * The current email marketing state of the customer.
     */
    @JsonProperty("marketingState")
    private CustomerMarketingState marketingState;

    /**
     * The marketing subscription opt-in level at the time of consent.
     */
    @JsonProperty("marketingOptInLevel")
    private CustomerMarketingOptInLevel marketingOptInLevel;

    /**
     * The date and time when the customer consented to receive marketing emails.
     */
    @JsonProperty("consentUpdatedAt")
    private DateTime consentUpdatedAt;
}
