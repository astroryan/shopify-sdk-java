package io.github.astroryan.commerce.shopify.model.businessentity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class BusinessEntityConnection {
    private List<BusinessEntityEdge> edges;
    private PageInfo pageInfo;
}
