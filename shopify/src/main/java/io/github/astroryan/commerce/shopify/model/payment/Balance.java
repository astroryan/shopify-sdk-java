package io.github.astroryan.commerce.shopify.model.payment;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.MoneyV2;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents account balance information.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Balance {

    @JsonProperty("available")
    private List<MoneyV2> available;

    @JsonProperty("pending")
    private List<MoneyV2> pending;

    @JsonProperty("reserved")
    private List<MoneyV2> reserved;
}
