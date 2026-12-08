package com.shopify.sdk.model.carttransform;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CartTransformEdge {
    private CartTransform node;
    private String cursor;
}
