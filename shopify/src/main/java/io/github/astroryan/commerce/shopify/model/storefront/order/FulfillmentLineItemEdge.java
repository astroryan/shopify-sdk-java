package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for FulfillmentLineItem in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FulfillmentLineItemEdge {

    @JsonProperty("node")
    private FulfillmentLineItem node;

    @JsonProperty("cursor")
    private String cursor;
}
