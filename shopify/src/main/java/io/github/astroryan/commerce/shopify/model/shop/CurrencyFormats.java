package io.github.astroryan.commerce.shopify.model.shop;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents currency formats for a shop.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CurrencyFormats {

    @JsonProperty("moneyFormat")
    private String moneyFormat;

    @JsonProperty("moneyInEmailsFormat")
    private String moneyInEmailsFormat;

    @JsonProperty("moneyWithCurrencyFormat")
    private String moneyWithCurrencyFormat;

    @JsonProperty("moneyWithCurrencyInEmailsFormat")
    private String moneyWithCurrencyInEmailsFormat;
}
