package io.github.astroryan.commerce.shopify.model.customer;

/**
 * The marketing consent state of a customer's phone number (API version 2026-07 and later).
 */
public enum CustomerMarketingConsentState {
    /**
     * The customer has never subscribed to marketing.
     */
    NEVER_SUBSCRIBED,

    /**
     * The customer is in the process of subscribing to marketing.
     */
    PENDING,

    /**
     * The customer is subscribed to marketing.
     */
    SUBSCRIBED,

    /**
     * The customer isn't currently subscribed to marketing but was previously subscribed.
     */
    UNSUBSCRIBED,

    /**
     * The customer's personal data is erased.
     */
    REDACTED
}
