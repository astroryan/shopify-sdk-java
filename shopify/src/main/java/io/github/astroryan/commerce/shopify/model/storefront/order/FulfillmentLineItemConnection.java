package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Connection for paginated fulfillment line items.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FulfillmentLineItemConnection {

    @JsonProperty("edges")
    private List<FulfillmentLineItemEdge> edges;

    @JsonProperty("pageInfo")
    private PageInfo pageInfo;

    @JsonProperty("nodes")
    private List<FulfillmentLineItem> nodes;
}
