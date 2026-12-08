package com.shopify.sdk.model.location;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopify.sdk.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class LocationConnection {
    private List<LocationEdge> edges;
    private PageInfo pageInfo;
}
