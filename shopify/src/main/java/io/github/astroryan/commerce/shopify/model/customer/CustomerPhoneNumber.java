package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.DateTime;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * A customer's phone number and its SMS marketing consent.
 * <p>
 * {@code smsMarketingConsent} exists from API version 2026-10. Shopify marks the flat
 * {@code marketing*} fields as deprecated in every supported version, but they are the
 * only way to read SMS consent from this type in 2026-01 to 2026-07.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CustomerPhoneNumber {

    /**
     * The customer's default phone number.
     */
    @JsonProperty("phoneNumber")
    private String phoneNumber;

    /**
     * The SMS marketing consent for this phone number (API version 2026-10 and later).
     */
    @JsonProperty("smsMarketingConsent")
    private CustomerSmsMarketingConsent smsMarketingConsent;

    /**
     * Whether the customer has subscribed to SMS marketing.
     */
    @Deprecated // Deprecated by Shopify: Use `smsMarketingConsent.state` (2026-10+) instead.
    @JsonProperty("marketingState")
    private CustomerSmsMarketingState marketingState;

    /**
     * The marketing subscription opt-in level at the time of consent.
     */
    @Deprecated // Deprecated by Shopify: Use `smsMarketingConsent.optInLevel` (2026-10+) instead.
    @JsonProperty("marketingOptInLevel")
    private CustomerMarketingOptInLevel marketingOptInLevel;

    /**
     * The source from which the SMS marketing consent was collected.
     */
    @Deprecated // Deprecated by Shopify: Use `smsMarketingConsent.collectedFrom` (2026-10+) instead.
    @JsonProperty("marketingCollectedFrom")
    private CustomerConsentCollectedFrom marketingCollectedFrom;

    /**
     * The date and time at which the marketing consent was updated.
     */
    @Deprecated // Deprecated by Shopify: Use `smsMarketingConsent.updatedAt` (2026-10+) instead.
    @JsonProperty("marketingUpdatedAt")
    private DateTime marketingUpdatedAt;
}
