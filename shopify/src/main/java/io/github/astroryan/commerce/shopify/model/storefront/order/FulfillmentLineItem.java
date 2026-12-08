package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a fulfillment line item.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FulfillmentLineItem {

    @JsonProperty("lineItem")
    private OrderLineItem lineItem;

    @JsonProperty("quantity")
    private Integer quantity;
}
