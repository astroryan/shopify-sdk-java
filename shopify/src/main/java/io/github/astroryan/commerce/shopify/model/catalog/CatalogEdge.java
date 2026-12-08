package io.github.astroryan.commerce.shopify.model.catalog;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class CatalogEdge {
    private Catalog node;
    private String cursor;
}
