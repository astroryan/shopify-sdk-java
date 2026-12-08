package io.github.astroryan.commerce.shopify.model.fulfillment;

import com.fasterxml.jackson.annotation.JsonCreator;

public enum FulfillmentStatus {
    @Deprecated // Deprecated by Shopify: This is a legacy status and is due to be deprecated.
    PENDING("pending"),
    @Deprecated // Deprecated by Shopify: This is a legacy status and is due to be deprecated.
    OPEN("open"),
    SUCCESS("success"),
    CANCELLED("cancelled"),
    ERROR("error"),
    FAILURE("failure");
    
    private final String value;
    
    FulfillmentStatus(String value) {
        this.value = value;
    }
    
    public String getValue() {
        return value;
    }
    
    // The REST Fulfillment resource sends the lowercase value, GraphQL the constant name;
    // an unknown status maps to null instead of failing the whole response.
    @JsonCreator
    static FulfillmentStatus fromJson(String value) {
        for (FulfillmentStatus status : values()) {
            if (status.value.equals(value) || status.name().equals(value)) {
                return status;
            }
        }
        return null;
    }

    public static FulfillmentStatus fromValue(String value) {
        if (value == null) {
            return null;
        }
        
        for (FulfillmentStatus status : values()) {
            if (status.value.equals(value)) {
                return status;
            }
        }
        
        throw new IllegalArgumentException("Unknown fulfillment status: " + value);
    }
    
    public boolean isCompleted() {
        return this == SUCCESS;
    }
    
    public boolean isFailed() {
        return this == CANCELLED || this == ERROR || this == FAILURE;
    }
    
    public boolean isPending() {
        return this == PENDING || this == OPEN;
    }
}