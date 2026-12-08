package com.shopify.sdk.model.validation;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ValidationEdge {
    private Validation node;
    private String cursor;
}
