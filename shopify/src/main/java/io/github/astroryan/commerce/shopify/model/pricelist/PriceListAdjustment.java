package io.github.astroryan.commerce.shopify.model.pricelist;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Price list adjustment configuration.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class PriceListAdjustment {

    @JsonProperty("type")
    private PriceListAdjustmentType type;

    @JsonProperty("value")
    private BigDecimal value;
}
