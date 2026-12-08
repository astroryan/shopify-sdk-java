package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The type of delivery method definition.
 */
public enum DeliveryMethodDefinitionType {
    /**
     * A merchant-defined rate.
     */
    MERCHANT("MERCHANT"),

    /**
     * A carrier-calculated rate.
     */
    PARTICIPANT("PARTICIPANT");

    private final String value;

    DeliveryMethodDefinitionType(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static DeliveryMethodDefinitionType fromValue(String value) {
        for (DeliveryMethodDefinitionType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        return null;
    }
}
