package io.github.astroryan.commerce.shopify.model.market;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Currency setting.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CurrencySetting {

    @JsonProperty("currencyCode")
    private String currencyCode;

    @JsonProperty("currencyName")
    private String currencyName;
}
