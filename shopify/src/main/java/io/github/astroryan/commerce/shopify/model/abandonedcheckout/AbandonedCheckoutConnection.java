package com.shopify.sdk.model.abandonedcheckout;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopify.sdk.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class AbandonedCheckoutConnection {
    private List<AbandonedCheckoutEdge> edges;
    private PageInfo pageInfo;
}
