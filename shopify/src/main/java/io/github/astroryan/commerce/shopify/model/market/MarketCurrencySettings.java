package io.github.astroryan.commerce.shopify.model.market;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Currency settings for a market.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MarketCurrencySettings {

    @JsonProperty("baseCurrency")
    private CurrencySetting baseCurrency;

    @JsonProperty("localCurrencies")
    private Boolean localCurrencies;
}
