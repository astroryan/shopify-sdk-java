package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * Represents the state of a customer's account.
 */
public enum CustomerState {
    /**
     * The customer has not yet completed setting up their account.
     */
    DISABLED("DISABLED"),

    /**
     * The customer has completed setting up their account.
     */
    ENABLED("ENABLED"),

    /**
     * The customer has declined the email invite to create an account.
     */
    DECLINED("DECLINED"),

    /**
     * The customer has been invited to create an account.
     */
    INVITED("INVITED");

    private final String value;

    CustomerState(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static CustomerState fromValue(String value) {
        for (CustomerState state : values()) {
            if (state.value.equalsIgnoreCase(value)) {
                return state;
            }
        }
        return null;
    }
}
