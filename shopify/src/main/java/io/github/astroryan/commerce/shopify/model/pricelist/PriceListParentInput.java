package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for parent price list configuration.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceListParentInput {

    @JsonProperty("adjustment")
    private PriceListAdjustmentInput adjustment;

    @JsonProperty("settings")
    private PriceListParentSettingsInput settings;
}
