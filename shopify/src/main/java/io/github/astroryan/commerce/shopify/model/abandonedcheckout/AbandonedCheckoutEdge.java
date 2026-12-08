package com.shopify.sdk.model.abandonedcheckout;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AbandonedCheckoutEdge {
    private AbandonedCheckout node;
    private String cursor;
}
