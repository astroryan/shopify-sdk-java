package com.shopify.sdk.model.businessentity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.shopify.sdk.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class BusinessEntityConnection {
    private List<BusinessEntityEdge> edges;
    private PageInfo pageInfo;
}
