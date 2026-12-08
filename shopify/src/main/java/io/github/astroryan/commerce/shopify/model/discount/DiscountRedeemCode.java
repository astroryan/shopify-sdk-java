package io.github.astroryan.commerce.shopify.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

/**
 * Represents a redeem code for a discount.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DiscountRedeemCode {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("code")
    private String code;

    @JsonProperty("asyncUsageCount")
    private Integer asyncUsageCount;

    @JsonProperty("createdAt")
    private OffsetDateTime createdAt;
}
