package io.github.astroryan.commerce.shopify.model.customer;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The source of the consent collected from the customer.
 */
public enum CustomerConsentCollectedFrom {
    /**
     * The customer provided consent on the shop's website.
     */
    SHOPIFY("SHOPIFY"),

    /**
     * The customer provided consent through some other method.
     */
    OTHER("OTHER");

    private final String value;

    CustomerConsentCollectedFrom(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static CustomerConsentCollectedFrom fromValue(String value) {
        for (CustomerConsentCollectedFrom source : values()) {
            if (source.value.equalsIgnoreCase(value)) {
                return source;
            }
        }
        return OTHER;
    }
}
