package io.github.astroryan.commerce.shopify.model.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.github.astroryan.commerce.shopify.model.common.PageInfo;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CatalogConnection {
    private List<CatalogEdge> edges;
    private PageInfo pageInfo;
}
