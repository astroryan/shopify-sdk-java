package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for customer email marketing consent.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class CustomerEmailMarketingConsentInput {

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
