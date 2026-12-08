package io.github.astroryan.commerce.shopify.model.common;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Input for money values.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MoneyInput {

    @JsonProperty("amount")
    private String amount;

    @JsonProperty("currencyCode")
    private String currencyCode;
}
