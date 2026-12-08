package io.github.astroryan.commerce.shopify.model.storefront.order;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents tracking information for a fulfillment.
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class FulfillmentTrackingInfo {

    @JsonProperty("number")
    private String number;

    @JsonProperty("url")
    private String url;
}
