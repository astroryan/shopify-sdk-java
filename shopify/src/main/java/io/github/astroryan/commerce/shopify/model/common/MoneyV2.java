package io.github.astroryan.commerce.shopify.model.common;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * Represents a monetary value with currency code.
 * The standard money type used in Shopify GraphQL API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class MoneyV2 {

    @JsonProperty("amount")
    private String amount;

    @JsonProperty("currencyCode")
    private String currencyCode;

    /**
     * Gets the amount as a BigDecimal for calculations.
     *
     * @return the amount as BigDecimal
     */
    public BigDecimal getAmountAsBigDecimal() {
        return amount != null ? new BigDecimal(amount) : null;
    }

    /**
     * Creates a MoneyV2 instance from a BigDecimal amount.
     *
     * @param amount the amount
     * @param currencyCode the currency code (e.g., "USD", "EUR")
     * @return a new MoneyV2 instance
     */
    public static MoneyV2 of(BigDecimal amount, String currencyCode) {
        return new MoneyV2(amount != null ? amount.toPlainString() : null, currencyCode);
    }

    /**
     * Creates a MoneyV2 instance from a double amount.
     *
     * @param amount the amount
     * @param currencyCode the currency code (e.g., "USD", "EUR")
     * @return a new MoneyV2 instance
     */
    public static MoneyV2 of(double amount, String currencyCode) {
        return new MoneyV2(BigDecimal.valueOf(amount).toPlainString(), currencyCode);
    }
}
