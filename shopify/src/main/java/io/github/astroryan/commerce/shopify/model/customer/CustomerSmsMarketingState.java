package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The possible SMS marketing states for a customer.
 */
public enum CustomerSmsMarketingState {
    /**
     * The customer has not subscribed to SMS marketing.
     */
    NOT_SUBSCRIBED("NOT_SUBSCRIBED"),

    /**
     * The customer is in the process of subscribing to SMS marketing.
     */
    PENDING("PENDING"),

    /**
     * The customer is subscribed to SMS marketing.
     */
    SUBSCRIBED("SUBSCRIBED"),

    /**
     * The customer has unsubscribed from SMS marketing.
     */
    UNSUBSCRIBED("UNSUBSCRIBED"),

    /**
     * The customer's SMS marketing data has been redacted.
     */
    REDACTED("REDACTED");

    private final String value;

    CustomerSmsMarketingState(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static CustomerSmsMarketingState fromValue(String value) {
        for (CustomerSmsMarketingState state : values()) {
            if (state.value.equalsIgnoreCase(value)) {
                return state;
            }
        }
        return null;
    }
}
