package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The possible email marketing states for a customer.
 */
public enum CustomerMarketingState {
    /**
     * The customer has not subscribed to marketing.
     */
    NOT_SUBSCRIBED("NOT_SUBSCRIBED"),

    /**
     * The customer has subscribed to marketing and is in pending double opt-in.
     */
    PENDING("PENDING"),

    /**
     * The customer is subscribed to marketing.
     */
    SUBSCRIBED("SUBSCRIBED"),

    /**
     * The customer has unsubscribed from marketing.
     */
    UNSUBSCRIBED("UNSUBSCRIBED"),

    /**
     * The customer has been redeemed from marketing.
     */
    REDACTED("REDACTED"),

    /**
     * The customer's marketing status is invalid.
     */
    INVALID("INVALID");

    private final String value;

    CustomerMarketingState(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static CustomerMarketingState fromValue(String value) {
        for (CustomerMarketingState state : values()) {
            if (state.value.equalsIgnoreCase(value)) {
                return state;
            }
        }
        return null;
    }
}
