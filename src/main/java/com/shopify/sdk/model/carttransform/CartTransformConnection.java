package com.shopify.sdk.model.carttransform;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopify.sdk.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CartTransformConnection {
    private List<CartTransformEdge> edges;
    private PageInfo pageInfo;
}
