package com.shopify.sdk.model.businessentity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class BusinessEntityEdge {
    private BusinessEntity node;
    private String cursor;
}
