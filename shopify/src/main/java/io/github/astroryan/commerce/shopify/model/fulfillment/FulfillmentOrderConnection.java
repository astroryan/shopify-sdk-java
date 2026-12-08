package com.shopify.sdk.model.fulfillment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopify.sdk.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class FulfillmentOrderConnection {
    private List<FulfillmentOrderEdge> edges;
    private PageInfo pageInfo;
}
