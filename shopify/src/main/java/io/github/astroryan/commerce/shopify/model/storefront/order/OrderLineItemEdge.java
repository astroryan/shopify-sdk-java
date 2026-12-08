package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Edge wrapper for OrderLineItem in pagination.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class OrderLineItemEdge {

    @JsonProperty("node")
    private OrderLineItem node;

    @JsonProperty("cursor")
    private String cursor;
}
