package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Input for price list adjustment configuration.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PriceListAdjustmentInput {

    @JsonProperty("type")
    private PriceListAdjustmentType type;

    @JsonProperty("value")
    private BigDecimal value;
}
