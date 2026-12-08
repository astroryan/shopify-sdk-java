package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The marketing subscription opt-in level.
 */
public enum CustomerMarketingOptInLevel {
    /**
     * The customer started receiving marketing emails after a single opt-in.
     */
    SINGLE_OPT_IN("SINGLE_OPT_IN"),

    /**
     * After providing their email, the customer received a confirmation email.
     */
    CONFIRMED_OPT_IN("CONFIRMED_OPT_IN"),

    /**
     * The marketing email subscription opt-in level is unknown.
     */
    UNKNOWN("UNKNOWN");

    private final String value;

    CustomerMarketingOptInLevel(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static CustomerMarketingOptInLevel fromValue(String value) {
        for (CustomerMarketingOptInLevel level : values()) {
            if (level.value.equalsIgnoreCase(value)) {
                return level;
            }
        }
        return UNKNOWN;
    }
}
