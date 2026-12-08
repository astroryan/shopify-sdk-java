package com.shopify.sdk.model.returns;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.shopify.sdk.model.common.ID;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Reference to a fulfillment line item.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FulfillmentLineItemReference {

    @JsonProperty("id")
    private ID id;

    @JsonProperty("lineItem")
    private LineItemReference lineItem;
}
