package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

/**
 * Represents a fulfillment in the Storefront API.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Fulfillment {

    @JsonProperty("trackingCompany")
    private String trackingCompany;

    @JsonProperty("trackingInfo")
    private List<FulfillmentTrackingInfo> trackingInfo;

    @JsonProperty("fulfillmentLineItems")
    private FulfillmentLineItemConnection fulfillmentLineItems;
}
