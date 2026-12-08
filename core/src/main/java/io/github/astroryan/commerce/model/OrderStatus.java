package io.github.astroryan.commerce.model;

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;

public enum OrderStatus {
    OPEN, CLOSED, CANCELLED,
    @JsonEnumDefaultValue UNKNOWN
}
