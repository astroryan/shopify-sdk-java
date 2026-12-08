package com.shopify.sdk.model.fulfillment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class FulfillmentOrderEdge {
    private FulfillmentOrder node;
    private String cursor;
}
