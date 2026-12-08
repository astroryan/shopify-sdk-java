package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A customer's email address and its marketing state.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerEmailAddress {

    /**
     * The customer's default email address.
     */
    @JsonProperty("emailAddress")
    private String emailAddress;

    /**
     * The marketing subscription opt-in level at the time of consent.
     */
    @JsonProperty("marketingOptInLevel")
    private CustomerMarketingOptInLevel marketingOptInLevel;

    /**
     * Whether the customer has subscribed to email marketing.
     */
    @JsonProperty("marketingState")
    private CustomerMarketingState marketingState;

    /**
     * The URL to unsubscribe from email marketing.
     */
    @JsonProperty("marketingUnsubscribeUrl")
    private String marketingUnsubscribeUrl;

    /**
     * The date and time at which the marketing consent was updated.
     */
    @JsonProperty("marketingUpdatedAt")
    private DateTime marketingUpdatedAt;

    /**
     * Whether the email address is formatted correctly.
     */
    @JsonProperty("validFormat")
    private Boolean validFormat;
}
