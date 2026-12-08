package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * The SMS marketing consent attached to a customer's phone number.
 * Available from API version 2026-10 as {@code CustomerPhoneNumber.smsMarketingConsent}.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerSmsMarketingConsent {

    /**
     * The current SMS marketing consent state.
     */
    @JsonProperty("state")
    private CustomerMarketingConsentState state;

    /**
     * The marketing subscription opt-in level at the time of consent.
     */
    @JsonProperty("optInLevel")
    private CustomerMarketingOptInLevel optInLevel;

    /**
     * The source from which the consent was collected.
     */
    @JsonProperty("collectedFrom")
    private CustomerConsentCollectedFrom collectedFrom;

    /**
     * The date and time at which the consent was updated.
     */
    @JsonProperty("updatedAt")
    private DateTime updatedAt;
}
