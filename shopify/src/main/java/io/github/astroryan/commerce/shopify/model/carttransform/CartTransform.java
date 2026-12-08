package io.github.astroryan.commerce.shopify.model.carttransform;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CartTransform {
    private String id;
    private String functionId;
    private boolean blockOnFailure;
}
