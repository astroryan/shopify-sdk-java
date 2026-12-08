package io.github.astroryan.commerce.shopify.model.storefront.product;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents unit price measurement for a variant.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UnitPriceMeasurement {

    @JsonProperty("measuredType")
    private String measuredType;

    @JsonProperty("quantityUnit")
    private String quantityUnit;

    @JsonProperty("quantityValue")
    private Double quantityValue;

    @JsonProperty("referenceUnit")
    private String referenceUnit;

    @JsonProperty("referenceValue")
    private Integer referenceValue;
}
