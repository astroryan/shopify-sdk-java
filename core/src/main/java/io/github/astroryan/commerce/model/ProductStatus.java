package io.github.astroryan.commerce.model;

import com.fasterxml.jackson.annotation.JsonEnumDefaultValue;

public enum ProductStatus {
    ACTIVE, DRAFT, ARCHIVED,
    @JsonEnumDefaultValue UNKNOWN
}
