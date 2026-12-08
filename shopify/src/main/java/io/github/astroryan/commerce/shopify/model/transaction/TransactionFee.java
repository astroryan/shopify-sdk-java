package io.github.astroryan.commerce.shopify.model.transaction;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a fee associated with a transaction.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class TransactionFee {

    @JsonProperty("id")
    private String id;

    @JsonProperty("amount")
    private MoneyV2 amount;

    @JsonProperty("flatFee")
    private MoneyV2 flatFee;

    @JsonProperty("flatFeeName")
    private String flatFeeName;

    @JsonProperty("rate")
    private String rate;

    @JsonProperty("rateName")
    private String rateName;

    @JsonProperty("taxAmount")
    private MoneyV2 taxAmount;

    @JsonProperty("type")
    private String type;
}
