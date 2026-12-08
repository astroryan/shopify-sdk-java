package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for customer SMS marketing consent.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CustomerSmsMarketingConsentInput {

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
    @Deprecated // Not a field of CustomerSmsMarketingConsentInput in the Admin GraphQL API (2026-01 to 2026-10).
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @JsonProperty("consentCollectedFrom")
    private CustomerConsentCollectedFrom consentCollectedFrom;
}
