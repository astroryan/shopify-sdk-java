package io.github.astroryan.commerce.shopify.model.shipping;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

/**
 * The type of carrier service.
 */
public enum CarrierServiceType {
    /**
     * A legacy carrier service.
     */
    LEGACY("LEGACY"),

    /**
     * An API-based carrier service.
     */
    API("API");

    private final String value;

    CarrierServiceType(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static CarrierServiceType fromValue(String value) {
        for (CarrierServiceType type : values()) {
            if (type.value.equalsIgnoreCase(value)) {
                return type;
            }
        }
        return null;
    }
}
