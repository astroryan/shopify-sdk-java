package com.shopify.sdk.model.discount;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.Edge;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;

/**
 * An edge in a discount redeem code connection.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
@EqualsAndHashCode(callSuper = true)
public class DiscountRedeemCodeEdge extends Edge<DiscountRedeemCode> {

    @JsonProperty("node")
    private DiscountRedeemCode node;

    @JsonProperty("cursor")
    private String cursor;
}
