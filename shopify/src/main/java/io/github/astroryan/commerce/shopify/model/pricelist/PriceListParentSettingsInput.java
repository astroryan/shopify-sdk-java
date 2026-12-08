package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for parent price list settings.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceListParentSettingsInput {

    @JsonProperty("compareAtMode")
    private PriceListCompareAtMode compareAtMode;
}
