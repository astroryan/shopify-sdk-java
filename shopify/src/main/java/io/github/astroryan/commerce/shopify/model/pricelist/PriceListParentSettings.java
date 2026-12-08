package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Settings for parent price list inheritance.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PriceListParentSettings {

    @JsonProperty("compareAtMode")
    private PriceListCompareAtMode compareAtMode;
}
