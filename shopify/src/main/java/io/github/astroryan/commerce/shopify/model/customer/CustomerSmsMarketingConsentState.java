package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The customer's SMS marketing consent state.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerSmsMarketingConsentState {

    /**
     * The current SMS marketing state of the customer.
     */
    @JsonProperty("marketingState")
    private CustomerSmsMarketingState marketingState;

    /**
     * The marketing subscription opt-in level at the time of consent.
     */
    @JsonProperty("marketingOptInLevel")
    private CustomerMarketingOptInLevel marketingOptInLevel;

    /**
     * The date and time when the customer consented to receive SMS marketing.
     */
    @JsonProperty("consentUpdatedAt")
    private DateTime consentUpdatedAt;

    /**
     * The source from which the SMS marketing consent was collected.
     */
    @JsonProperty("consentCollectedFrom")
    private CustomerConsentCollectedFrom consentCollectedFrom;
}
